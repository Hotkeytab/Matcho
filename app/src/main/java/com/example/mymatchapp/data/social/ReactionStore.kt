package com.example.mymatchapp.data.social

import com.example.mymatchapp.data.api.ApiException
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Ma réaction à envoyer : [emoji] vide = la retirer. */
internal data class QueuedReaction(val peer: Long, val messageId: Long, val emoji: String)

/**
 * Un fichier par message (noBackupFilesDir) : seule la dernière intention compte, et PUT/DELETE
 * étant idempotents, une reprise après coupure n'envoie jamais de doublon.
 */
internal class ReactionStore(private val root: File) {
    private fun directory(owner: Long) = File(root, owner.toString())
    private fun file(owner: Long, r: QueuedReaction) = File(directory(owner), "${r.peer}_${r.messageId}.r")

    @Synchronized fun list(owner: Long): List<QueuedReaction> {
        val dir = directory(owner)
        if (!dir.isDirectory) return emptyList()
        return (dir.listFiles() ?: throw IOException("File inaccessible"))
            .filter { it.extension == "r" }
            .sortedBy { it.lastModified() }
            .mapNotNull { path ->
                val ids = path.nameWithoutExtension.split('_')
                if (ids.size != 2) return@mapNotNull null
                val peer = ids[0].toLongOrNull() ?: return@mapNotNull null
                val message = ids[1].toLongOrNull() ?: return@mapNotNull null
                if (peer <= 0 || peer == owner || message <= 0) return@mapNotNull null
                val emoji = path.readText()
                if (valid(emoji)) QueuedReaction(peer, message, emoji) else null
            }
    }

    @Synchronized fun put(owner: Long, r: QueuedReaction) {
        require(owner > 0 && r.peer > 0 && r.peer != owner && r.messageId > 0 && valid(r.emoji))
        val dir = directory(owner)
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Stockage indisponible")
        val temp = File(dir, "${r.peer}_${r.messageId}.tmp")
        try {
            FileOutputStream(temp).use { out ->
                out.write(r.emoji.toByteArray())
                out.fd.sync()
            }
            if (!temp.renameTo(file(owner, r))) throw IOException("Enregistrement impossible")
        } finally {
            temp.delete()
        }
    }

    /** Retire l'intention seulement si elle n'a pas changé pendant l'envoi. */
    @Synchronized fun confirm(owner: Long, r: QueuedReaction) {
        val path = file(owner, r)
        if (path.exists() && path.readText() == r.emoji && !path.delete()) {
            throw IOException("Suppression impossible")
        }
    }

    private fun valid(emoji: String) = emoji.isEmpty() || emoji in Reactions.codes
}

/** Envoie les réactions en attente. Renvoie vrai s'il faut réessayer plus tard. */
internal suspend fun flushReactions(
    store: ReactionStore,
    owner: Long,
    active: () -> Boolean,
    send: suspend (QueuedReaction) -> Unit,
    changed: (QueuedReaction, failureCode: Int?) -> Unit,
): Boolean {
    for (entry in store.list(owner)) {
        if (!active()) return true
        val failureCode = try {
            send(entry)
            null
        } catch (e: ApiException) {
            // Message supprimé, contact retiré… : abandon de cette seule réaction.
            if (e.code !in 400..499 || e.code in listOf(401, 408, 425, 429)) return true
            e.code
        } catch (_: IOException) {
            return true
        }
        store.confirm(owner, entry)
        changed(entry, failureCode)
    }
    return false
}
