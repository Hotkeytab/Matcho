package com.example.mymatchapp.ui.astral

import android.app.ActivityManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.filament.*
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.UiHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max

/**
 * Process-wide Filament state shared by every companion on screen: one engine, the gltfio
 * materials, the lights and a single frame loop. Filament is used from the main thread only.
 * The engine lives for the whole process so opening a screen never pays its start-up again.
 */
internal object Stage {
    private const val TAG = "Creature3D"
    private var support: Boolean? = null
    private var started = false
    lateinit var engine: Engine; private set
    lateinit var ambient: IndirectLight; private set
    /** Opaque and translucent companion surfaces, built from assets/materials (matc 1.82.0). */
    lateinit var solid: Material; private set
    lateinit var fade: Material; private set
    /** Seamless furry body, skinned on the GPU. */
    lateinit var plush: Material; private set
    private val geometry = HashMap<Shape, Pair<VertexBuffer, IndexBuffer>>()
    var sun = 0; private set
    var fill = 0; private set
    /** True once the companion shaders are compiled, so the first frame does not stall the UI. */
    var warm = false; private set
    /** True when nothing is left to prepare: shaders ready, or no 3D on this device. */
    val settled get() = warm || support == false
    private val begun = System.nanoTime()
    private val views = ArrayList<CreatureView>()
    private var looping = false
    private val builds = LruCache<String, Figure>(40)

    /** Filament needs OpenGL ES 3.0 and its native libraries. False when either is missing. */
    fun available(context: Context): Boolean = support ?: runCatching {
        val am = context.getSystemService(ActivityManager::class.java)
        check(am.deviceConfigurationInfo.reqGlEsVersion >= 0x30000)
        Filament.init()
    }.isSuccess.also { support = it }

    /**
     * Starts the engine and compiles the companion shaders with an offscreen frame.
     * Safe to call repeatedly; MainActivity calls it behind the splash screen.
     */
    fun prepare(context: Context): Boolean {
        if (started) return true
        if (!available(context)) return false
        return runCatching { start(context) }.onFailure {
            android.util.Log.w(TAG, "Moteur 3D indisponible", it)
            support = false
        }.isSuccess
    }

    private fun start(context: Context) {
        engine = Engine.create()
        fun material(name: String): Material {
            val bytes = context.assets.open("materials/$name.filamat").use { it.readBytes() }
            return Material.Builder().payload(direct(bytes), bytes.size).build(engine)
        }
        solid = material("companion")
        fade = material("companion_fade")
        plush = material("plush")
        for (shape in Shape.entries) geometry[shape] = upload(Mesh.of(shape))
        sun = EntityManager.get().create()
        fill = EntityManager.get().create()
        // Warm key light from the top left and a cool rim from behind, like a toy photo set.
        LightManager.Builder(LightManager.Type.SUN)
            .color(1f, .95f, .88f).intensity(80_000f)
            .direction(.45f, -.8f, -.6f).sunAngularRadius(2f)
            .build(engine, sun)
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(.72f, .78f, 1f).intensity(38_000f)
            .direction(-.3f, -.2f, .9f)
            .build(engine, fill)
        ambient = IndirectLight.Builder().irradiance(1, floatArrayOf(1f, .95f, 1f)).intensity(38_000f).build(engine)
        started = true

        // The sample body is sculpted on a worker thread, then drawn on the main thread.
        val main = Handler(Looper.getMainLooper())
        Thread({
            val sample = build(4, coats[4].toInt(), 100, "hat", false)
            main.post { warmUp(sample) }
        }, "Matcho-sculpt").start()
    }

    /**
     * Draws a sample creature once into a small offscreen swap chain. This compiles exactly the
     * shader variants the companions need before any of them is on screen. GPUs without
     * parallel shader compilation (the emulator among them) would otherwise stall the first view.
     */
    private fun warmUp(figure: Figure) {
        val since = System.nanoTime()
        val size = 64
        val chain = engine.createSwapChain(size, size, SwapChain.CONFIG_TRANSPARENT)
        val renderer = engine.createRenderer()
        val scene = engine.createScene()
        val view = engine.createView()
        val eye = EntityManager.get().create()
        val camera = engine.createCamera(eye)
        val sample = Puppet(figure, scene)
        sample.pose(.5f, "love", .3f, "", Figure.fit)
        stageView(view, scene, camera, renderer)
        view.viewport = Viewport(0, 0, size, size)
        camera.setProjection(28.0, 1.0, .1, 30.0, Camera.Fov.VERTICAL)
        if (renderer.beginFrame(chain, 0)) { renderer.render(view); renderer.endFrame() }
        val fence = engine.createFence()
        engine.flush()
        val main = Handler(Looper.getMainLooper())
        fun finish() {
            engine.destroyFence(fence)
            sample.destroy()
            engine.destroyRenderer(renderer)
            engine.destroyView(view)
            engine.destroyScene(scene)
            engine.destroyCameraComponent(eye)
            EntityManager.get().destroy(eye)
            engine.destroySwapChain(chain)
            warm = true
            android.util.Log.i(TAG, "Shaders 3D prêts en ${"%.2f".format((System.nanoTime() - since) / 1e9)} s")
            loop()
        }
        val poll = object : Runnable {
            override fun run() {
                val done = fence.wait(Fence.Mode.DONT_FLUSH, 0) == Fence.FenceStatus.CONDITION_SATISFIED
                if (done || System.nanoTime() - since > 8_000_000_000L) finish() else main.postDelayed(this, 40)
            }
        }
        main.post(poll)
    }

    /** Shared look of every companion view: lights, transparency, antialiasing and camera. */
    fun stageView(view: View, scene: Scene, camera: Camera, renderer: Renderer) {
        view.scene = scene
        view.camera = camera
        view.blendMode = View.BlendMode.TRANSLUCENT
        view.antiAliasing = View.AntiAliasing.FXAA
        view.multiSampleAntiAliasingOptions = View.MultiSampleAntiAliasingOptions().apply { enabled = true; sampleCount = 4 }
        renderer.clearOptions = Renderer.ClearOptions().apply { clear = true; clearColor = doubleArrayOf(0.0, 0.0, 0.0, 0.0) }
        scene.addEntity(sun)
        scene.addEntity(fill)
        scene.indirectLight = ambient
        camera.setExposure(16f, 1f / 125f, 100f)
        camera.lookAt(0.0, .35, 4.9, 0.0, -.04, 0.0, 0.0, 1.0, 0.0)
    }

    /**
     * Builds (or reuses) a figure. Pure Kotlin, so it runs off the main thread. Figures are
     * shared between views; their animation scratch is only touched on the main thread.
     */
    fun build(sign: Int, coat: Int, level: Int, item: String, egg: Boolean): Figure {
        val key = "$sign/$coat/$level/$item/$egg"
        synchronized(builds) { builds.get(key)?.let { return it } }
        val figure = Figure(sign, coat, level, item, egg)
        figure.skins // sculpt the body here, never on the main thread
        synchronized(builds) { builds.put(key, figure) }
        return figure
    }

    fun mesh(shape: Shape) = geometry.getValue(shape)

    /** Positions plus tangent frames (required by lit materials), shared by all views. */
    private fun upload(mesh: Mesh): Pair<VertexBuffer, IndexBuffer> {
        val count = mesh.positions.size / 3
        val normals = FloatBuffer.wrap(mesh.normals)
        val orientation = SurfaceOrientation.Builder().vertexCount(count).normals(normals).build()
        val quats = FloatBuffer.allocate(count * 4)
        orientation.getQuatsAsFloat(quats)
        orientation.destroy()
        val vb = VertexBuffer.Builder().vertexCount(count).bufferCount(2)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .build(engine)
        vb.setBufferAt(engine, 0, floats(mesh.positions))
        vb.setBufferAt(engine, 1, floats(quats.array()))
        val ib = IndexBuffer.Builder().indexCount(mesh.indices.size).bufferType(IndexBuffer.Builder.IndexType.USHORT).build(engine)
        ib.setBuffer(engine, ByteBuffer.allocateDirect(mesh.indices.size * 2).order(ByteOrder.nativeOrder())
            .also { b -> mesh.indices.forEach { b.putShort(it) }; b.flip() })
        return vb to ib
    }

    /** GPU buffers of a sculpted body: position (also the rest pose for the fur), tangents, colour, joints. */
    fun upload(skin: Skin): Pair<VertexBuffer, IndexBuffer> {
        val count = skin.vertexCount
        val orientation = SurfaceOrientation.Builder().vertexCount(count).normals(FloatBuffer.wrap(skin.normals)).build()
        val quats = FloatBuffer.allocate(count * 4)
        orientation.getQuatsAsFloat(quats)
        orientation.destroy()
        val vb = VertexBuffer.Builder().vertexCount(count).bufferCount(5)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM0, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .attribute(VertexBuffer.VertexAttribute.COLOR, 2, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .attribute(VertexBuffer.VertexAttribute.BONE_INDICES, 3, VertexBuffer.AttributeType.USHORT4, 0, 8)
            .attribute(VertexBuffer.VertexAttribute.BONE_WEIGHTS, 4, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .build(engine)
        vb.setBufferAt(engine, 0, floats(skin.positions))
        vb.setBufferAt(engine, 1, floats(quats.array()))
        vb.setBufferAt(engine, 2, floats(skin.colors))
        vb.setBufferAt(engine, 3, ByteBuffer.allocateDirect(skin.bones.size * 2).order(ByteOrder.nativeOrder())
            .also { b -> b.asShortBuffer().put(skin.bones); b.limit(skin.bones.size * 2) })
        vb.setBufferAt(engine, 4, floats(skin.weights))
        val ib = IndexBuffer.Builder().indexCount(skin.indices.size).bufferType(IndexBuffer.Builder.IndexType.UINT).build(engine)
        ib.setBuffer(engine, ByteBuffer.allocateDirect(skin.indices.size * 4).order(ByteOrder.nativeOrder())
            .also { b -> b.asIntBuffer().put(skin.indices); b.limit(skin.indices.size * 4) })
        return vb to ib
    }

    private fun floats(v: FloatArray): ByteBuffer = ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder())
        .also { b -> b.asFloatBuffer().put(v); b.limit(v.size * 4) }

    fun direct(bytes: ByteArray): ByteBuffer =
        ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.flip() }

    fun seconds() = (System.nanoTime() - begun) / 1e9f

    fun add(view: CreatureView) { views += view; loop() }
    fun remove(view: CreatureView) { views -= view }

    /** Restarts the frame loop when a view needs drawing; it stops by itself when none does. */
    fun loop() {
        if (looping || !warm || views.none { it.wants }) return
        looping = true
        Choreographer.getInstance().postFrameCallback(frame)
    }

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(now: Long) {
            var any = false
            for (v in views.toTypedArray()) if (v.wants) { v.render(now); any = any || v.wants }
            looping = any
            if (any) Choreographer.getInstance().postFrameCallback(this)
        }
    }
}

/**
 * One companion on screen: its own scene, camera and swap chain on the shared [Stage] engine.
 * With [animate] off it draws until the image is presented, then stops costing frames.
 */
internal class CreatureView(context: Context, private val animate: Boolean) {
    private val engine = Stage.engine
    private val renderer = engine.createRenderer()
    private val scene = engine.createScene()
    private val view = engine.createView()
    private val cameraEntity = EntityManager.get().create()
    private val camera = engine.createCamera(cameraEntity)
    private val ui = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private val display = DisplayHelper(context)
    private var swapChain: SwapChain? = null
    private var texture: TextureView? = null
    private var resumed = false

    private var puppet: Puppet? = null
    private var item = ""
    private val spin = FloatArray(16)

    /** Yaw in degrees, 0 facing the viewer. */
    var yaw = 18f
    /** Accessoires portés (météo, saison) et regard imposé (doigt suivi), NaN sinon. */
    var props: Set<String> = emptySet()
        set(value) { if (field != value) { field = value; redraw() } }
    var gaze = Float.NaN
        set(value) { if (field != value && !(field.isNaN() && value.isNaN())) { field = value; redraw() } }
    var pitch = 0f
        set(value) { if (field != value) { field = value; redraw() } }
    private var mood = ""
    private var gesture = 0
    private var egg = false
    private var moodStart = -100f

    /** Called each time a new creature has actually been presented on screen. */
    var onReady: (() -> Unit)? = null
    private var fence: Fence? = null
    private var shown = false
    private var dirty = true
    private val born = System.nanoTime()

    init {
        Stage.stageView(view, scene, camera, renderer)

        ui.isOpaque = false
        ui.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { engine.destroySwapChain(it) }
                swapChain = engine.createSwapChain(surface, ui.swapChainFlags)
                texture?.display?.let { display.attach(renderer, it) }
                redraw()
            }
            override fun onDetachedFromSurface() {
                display.detach()
                swapChain?.let { engine.destroySwapChain(it); engine.flushAndWait() }
                swapChain = null
            }
            override fun onResized(width: Int, height: Int) {
                view.viewport = Viewport(0, 0, width, height)
                camera.setProjection(28.0, width.toDouble() / max(1, height), .1, 30.0, Camera.Fov.VERTICAL)
                redraw()
            }
        }
        Stage.add(this)
    }

    /** True while this view still has frames to draw. */
    val wants get() = resumed && puppet != null && (animate || dirty || !shown)

    fun attach(view: TextureView) {
        texture = view
        ui.attachTo(view)
    }

    /** Replaces the creature, for instance after a level or accessory change. */
    fun show(next: Figure, accessory: String) {
        drop()
        puppet = Puppet(next, scene)
        item = accessory
        egg = next.egg
        shown = false
        redraw()
    }

    /** Same contract as the 2D Familiar: a non-empty mood replays when it or [gesture] changes. */
    fun mood(next: String, gesture: Int) {
        if (next == mood && gesture == this.gesture) return
        mood = next
        this.gesture = gesture
        if (next.isNotBlank()) moodStart = Stage.seconds()
        redraw()
    }

    fun resume() { resumed = true; redraw() }
    fun pause() { resumed = false }

    private fun redraw() { dirty = true; Stage.loop() }

    fun render(now: Long) {
        val chain = swapChain ?: return
        val model = puppet ?: return
        fence?.let {
            if (it.wait(Fence.Mode.DONT_FLUSH, 0) == Fence.FenceStatus.CONDITION_SATISFIED) {
                engine.destroyFence(it)
                fence = null
                shown = true
                android.util.Log.i("Creature3D", "Compagnon affiché après ${"%.2f".format((System.nanoTime() - born) / 1e9)} s")
                onReady?.invoke()
            }
        }
        if (!animate && !dirty) return
        val t = Stage.seconds()
        val seconds = if (animate) t % 24f else .5f
        val progress = if (animate) ((t - moodStart) / moodSeconds(mood)).coerceIn(0f, 1f) else 1f
        M.mul(M.rotY(yaw), Figure.fit, spin)
        model.pose(seconds, mood, progress, item, spin, props, gaze, pitch)

        if (ui.isReadyToRender && renderer.beginFrame(chain, now)) {
            renderer.render(view)
            renderer.endFrame()
            if (!shown && fence == null) fence = engine.createFence()
            // A still view keeps drawing until its image is on screen, then rests.
            if (shown) dirty = false
        }
    }

    private fun drop() {
        puppet?.destroy()
        puppet = null
    }

    fun destroy() {
        Stage.remove(this)
        pause()
        ui.detach()
        texture = null
        fence?.let { engine.destroyFence(it) }
        fence = null
        drop()
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
    }
}

/**
 * A [Figure] placed in a scene: one renderable per part under a root entity, with one
 * material instance per paint. Parts are rigid; [pose] moves them every frame.
 */
internal class Puppet(private val figure: Figure, private val scene: Scene) {
    private val engine = Stage.engine
    private val root = EntityManager.get().create()
    private val parts = IntArray(figure.parts.size)
    private val matrices = Array(figure.parts.size) { FloatArray(16) }
    private val bodies = IntArray(figure.skins.size)
    private val buffers = figure.skins.map { Stage.upload(it) }
    private val bones = FloatArray(Joint.entries.size * 16)
    private val coat = Stage.plush.createInstance().apply {
        setParameter("fur", if (figure.egg) 0f else 1f)
        setParameter("roughness", if (figure.egg) .38f else .78f)
    }
    private val paints = figure.paints.map { p ->
        val alpha = (p.argb ushr 24 and 255) / 255f
        (if (alpha < 1f) Stage.fade else Stage.solid).createInstance().apply {
            setParameter("baseColor", Colors.RgbaType.SRGB,
                (p.argb shr 16 and 255) / 255f, (p.argb shr 8 and 255) / 255f, (p.argb and 255) / 255f, alpha)
            setParameter("roughness", p.rough)
            setParameter("glow", if (p.glow) .55f else 0f)
        }
    }

    init {
        val tm = engine.transformManager
        tm.create(root)
        val parent = tm.getInstance(root)
        val bounds = Box(0f, 0f, 0f, 1.1f, 1.1f, 1.1f)
        buffers.forEachIndexed { k, (vb, ib) ->
            val e = EntityManager.get().create()
            RenderableManager.Builder(1)
                .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib)
                .material(0, coat)
                .boundingBox(Box(0f, 0f, 0f, 90f, 90f, 90f)).culling(false)
                .castShadows(false).receiveShadows(false)
                .skinning(Joint.entries.size)
                .build(engine, e)
            tm.create(e, parent, M.identity())
            bodies[k] = e
        }
        figure.parts.forEachIndexed { i, part ->
            if (part.role != Role.Rigid || part.joint == Joint.LimbL || part.joint == Joint.LimbR) return@forEachIndexed
            val e = EntityManager.get().create()
            val (vb, ib) = Stage.mesh(part.shape)
            RenderableManager.Builder(1)
                .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib)
                .material(0, paints[part.paint])
                .boundingBox(bounds).culling(false)
                .castShadows(false).receiveShadows(false)
                .build(engine, e)
            tm.create(e, parent, part.local)
            parts[i] = e
        }
        scene.addEntity(root)
        scene.addEntities(bodies)
        scene.addEntities(parts.filter { it != 0 }.toIntArray())
    }

    fun pose(seconds: Float, mood: String, progress: Float, item: String, placement: FloatArray,
        props: Set<String> = emptySet(), gaze: Float = Float.NaN, pitch: Float = 0f) {
        figure.animate(seconds, mood, progress, item, matrices, props, gaze, pitch)
        val tm = engine.transformManager
        for (i in parts.indices) if (parts[i] != 0) tm.setTransform(tm.getInstance(parts[i]), matrices[i])
        val rm = engine.renderableManager
        for (k in bodies.indices) {
            figure.bones(k, bones)
            rm.setBonesAsMatrices(rm.getInstance(bodies[k]), bones, Joint.entries.size, 0)
        }
        tm.setTransform(tm.getInstance(root), placement)
    }

    fun destroy() {
        val all = parts.filter { it != 0 } + bodies.toList()
        scene.removeEntities(all.toIntArray())
        scene.remove(root)
        for (e in all) { engine.destroyEntity(e); EntityManager.get().destroy(e) }
        buffers.forEach { (vb, ib) -> engine.destroyVertexBuffer(vb); engine.destroyIndexBuffer(ib) }
        engine.destroyMaterialInstance(coat)
        engine.destroyEntity(root)
        EntityManager.get().destroy(root)
        paints.forEach { engine.destroyMaterialInstance(it) }
    }
}

/**
 * The companion in volume. Mood semantics follow the 2D Familiar: a non-empty [mood] plays
 * once per change of mood or [gesture]; "drag" and "sleep" hold while set. Nothing is drawn
 * until the creature is really on screen, then it fades in.
 */
@Composable
internal fun Creature3D(modifier: Modifier, sign: Int, coat: Int, level: Int, item: String,
    egg: Boolean, mood: String, gesture: Int, animate: Boolean, yaw: Float,
    props: Set<String> = emptySet(), gaze: Float = Float.NaN, pitch: Float = 0f, onUnavailable: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val appear = remember { Animatable(0f) }
    var ready by remember { mutableStateOf(false) }
    var engine by remember { mutableStateOf<CreatureView?>(null) }
    DisposableEffect(lifecycle, animate) {
        val r = runCatching { check(Stage.prepare(context)); CreatureView(context, animate) }
            .onFailure { android.util.Log.w("Creature3D", "Rendu 3D indisponible", it) }.getOrNull()
        if (r == null) onUnavailable()
        r?.onReady = { ready = true }
        engine = r
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> r?.resume()
                Lifecycle.Event.ON_PAUSE -> r?.pause()
                else -> Unit
            }
        }
        if (r != null) lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            engine = null
            r?.destroy()
        }
    }
    LaunchedEffect(ready) { if (ready) appear.animateTo(1f, tween(260)) }
    val current = engine ?: return Box(modifier)
    LaunchedEffect(current, sign, coat, level, item, egg) {
        try {
            val figure = withContext(Dispatchers.Default) { Stage.build(sign, coat, level, item, egg) }
            current.show(figure, item)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("Creature3D", "Compagnon 3D illisible", e)
            onUnavailable()
        }
    }
    SideEffect {
        current.yaw = yaw
        current.props = props
        current.gaze = gaze
        current.pitch = pitch
        current.mood(mood, gesture)
    }
    key(current) {
        AndroidView({ TextureView(it).apply { isOpaque = false; current.attach(this) } },
            modifier.graphicsLayer { alpha = appear.value })
    }
}

/**
 * The companion, drawn in 3D with Filament. The flat drawing remains only for previews and
 * devices without OpenGL ES 3. Flight props (cap, souvenirs) are still painted over the volume.
 */
@Composable
internal fun Familiar(sign: Int, modifier: Modifier, egg: Boolean = false, mood: String = "",
    level: Int = 1, item: String = "", animate: Boolean = true, gesture: Int = 0,
    flight: (() -> Float)? = null, destination: String? = null, angle: Float = 0f,
    props: Set<String> = emptySet(), gaze: Float = Float.NaN, pitch: Float = 0f) {
    val context = LocalContext.current
    val preview = LocalInspectionMode.current
    var gpu by remember { mutableStateOf(!preview && Stage.available(context)) }
    if (!gpu) return FlatFamiliar(sign, modifier, egg, mood, level, item, animate, gesture, flight, destination)
    val index = sign.coerceIn(0, 11)
    Box(modifier) {
        Creature3D(Modifier.matchParentSize(), index, coatOf(index, item).toArgb(), level, item, egg,
            mood, gesture, animate, (if (flight != null) 0f else 18f) + angle, props, gaze, pitch) { gpu = false }
        if (flight != null) Canvas(Modifier.matchParentSize()) {
            val unit = size.minDimension / 132f
            translate(size.width / 2, size.height / 2) {
                scale(unit, unit, Offset.Zero) {
                    val value = flight()
                    if (value < 0f) aviator(value) else souvenir(destination.orEmpty(), value)
                }
            }
        }
    }
}
