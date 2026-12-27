package com.example.mymatchapp.data.social

import com.example.mymatchapp.data.api.ApiException
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID

internal data class Draft(val kind: String, val body: String, val bytes: ByteArray? = null, val replyTo: Long? = null)

internal data class QueuedMessage(
    val sequence: Long,
    val owner: Long,
    val peer: Long,
    val key: String,
    val kind: String,
    val body: String,
    val failure: Int = 0,
    val replyTo: Long? = null,
) {
    fun placeholder() = DirectMessage(-sequence, owner, peer, body, kind = kind, clientId = key, replyTo = replyTo)
}

/** Un fichier par envoi dans noBackupFilesDir. Publication atomique après écriture du média complet. */
internal class MessageStore(private val root: File) {
    private var lastSequence = 0L
    private fun directory(owner: Long) = File(root, owner.toString())
    private fun file(entry: QueuedMessage) = File(directory(entry.owner), "${entry.sequence}.${entry.failure}.msg")

    @Synchronized fun list(owner: Long): List<QueuedMessage> {
        val dir = directory(owner)
        if (!dir.exists()) return emptyList()
        return (dir.listFiles() ?: throw IOException("File inaccessible"))
            .filter { it.extension == "msg" }
            .map { path ->
                val (seq, code) = path.nameWithoutExtension.split('.')
                DataInputStream(path.inputStream().buffered()).use { input ->
                    // Un destinataire négatif indique la présence de l’identifiant cité.
                    val peer = input.readLong()
                    val reply = if (peer < 0) input.readLong() else null
                    QueuedMessage(seq.toLong(), owner, kotlin.math.abs(peer), input.readUTF(),
                        input.readUTF(), input.readUTF(), code.toInt(), reply)
                }
            }.sortedBy { it.sequence }
    }

    @Synchronized fun add(owner: Long, peer: Long, draft: Draft): QueuedMessage {
        require(owner > 0 && peer > 0 && peer != owner)
        val dir = directory(owner)
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Stockage indisponible")
        val highest = dir.list()?.mapNotNull { it.substringBefore('.').toLongOrNull() }?.maxOrNull() ?: 0L
        lastSequence = maxOf(System.currentTimeMillis(), lastSequence + 1, highest + 1)
        val entry = QueuedMessage(lastSequence, owner, peer, UUID.randomUUID().toString(), draft.kind, draft.body, replyTo = draft.replyTo)
        val temp = File(dir, "${entry.key}.tmp")
        try {
            FileOutputStream(temp).use { stream ->
                val out = DataOutputStream(stream.buffered())
                out.writeLong(if (entry.replyTo == null) peer else -peer)
                entry.replyTo?.let(out::writeLong)
                out.writeUTF(entry.key)
                out.writeUTF(draft.kind)
                out.writeUTF(draft.body)
                draft.bytes?.let { out.write(it) }
                out.flush()
                stream.fd.sync()
            }
            if (!temp.renameTo(file(entry))) throw IOException("Enregistrement impossible")
        } finally {
            temp.delete()
        }
        return entry
    }

    fun bytes(entry: QueuedMessage): ByteArray = DataInputStream(file(entry).inputStream().buffered()).use {
        if (it.readLong() < 0) check(it.readLong() == entry.replyTo)
        check(it.readUTF() == entry.key)
        it.readUTF()
        it.readUTF()
        it.readBytes()
    }

    @Synchronized fun setFailure(entry: QueuedMessage, code: Int) {
        if (!file(entry).renameTo(file(entry.copy(failure = code)))) throw IOException("Mise à jour impossible")
    }

    /** Conserver les autres fils et les envois préparés après la confirmation. */
    @Synchronized fun removeThrough(owner: Long, peer: Long, through: Long) {
        list(owner).filter { it.peer == peer && it.sequence <= through }.forEach(::remove)
    }

    @Synchronized fun remove(entry: QueuedMessage) {
        if (!file(entry).delete()) throw IOException("Confirmation impossible")
    }
}

/** Appel sérialisé par MessageOutbox. Un refus définitif bloque uniquement le même fil. */
internal suspend fun flushMessages(
    store: MessageStore,
    owner: Long,
    active: () -> Boolean,
    send: suspend (QueuedMessage) -> DirectMessage,
    changed: (DirectMessage?) -> Unit,
): Boolean {
    val blocked = mutableSetOf<Long>()
    for (entry in store.list(owner)) {
        if (!active()) return true
        if (entry.failure in setOf(422, 507)) continue
        if (entry.failure != 0) blocked += entry.peer
        if (entry.peer in blocked) continue
        val sent = try {
            send(entry)
        } catch (e: ApiException) {
            if (e.code != 507 && (e.code !in 400..499 || e.code in listOf(401, 408, 425, 429))) return true
            store.setFailure(entry, e.code)
            if (e.code != 422 && e.code != 507) blocked += entry.peer
            changed(null)
            continue
        } catch (_: IOException) {
            return true
        }
        if (sent.sender != owner || sent.recipient != entry.peer || sent.id <= 0) return true
        store.remove(entry)
        changed(sent.copy(clientId = entry.key))
    }
    return false
}
