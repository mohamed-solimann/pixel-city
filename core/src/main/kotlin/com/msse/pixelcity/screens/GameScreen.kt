package com.msse.pixelcity.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Screen
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.math.Vector3
import com.msse.pixelcity.GameConfig
import com.msse.pixelcity.assets.Atlas
import com.msse.pixelcity.audio.GameAudio
import com.msse.pixelcity.entities.Car
import com.msse.pixelcity.entities.Dir
import com.msse.pixelcity.entities.Player
import com.msse.pixelcity.input.Controls
import com.msse.pixelcity.input.DemoDriver
import com.msse.pixelcity.render.CameraRig
import com.msse.pixelcity.render.FrameCapture
import com.msse.pixelcity.render.HudLayout
import com.msse.pixelcity.render.HudRenderer
import com.msse.pixelcity.render.UiTextures
import com.msse.pixelcity.render.WorldRenderer
import com.msse.pixelcity.world.CityGenerator
import com.msse.pixelcity.world.CityMap
import com.msse.pixelcity.world.PedestrianSystem
import com.msse.pixelcity.world.Signals
import com.msse.pixelcity.world.TrafficSystem
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The whole game loop: world simulation, driving, camera and HUD.
 */
class GameScreen(
    private val demoMode: Boolean = false,
    private val captureDir: String? = null
) : Screen {

    private val batch = SpriteBatch()
    private val atlas = Atlas()
    private val ui = UiTextures()
    private val map = CityMap()
    private val signals = Signals(GameConfig.BLOCKS)
    private lateinit var traffic: TrafficSystem
    private lateinit var peds: PedestrianSystem

    private val player = Player()
    private val cam = OrthographicCamera()
    private val hudCam = OrthographicCamera()
    private val rig = CameraRig(cam)

    private lateinit var world: WorldRenderer
    private lateinit var hud: HudRenderer
    private val font = BitmapFont()
    private val audio = GameAudio()

    val controls = Controls()

    var driving = false
        private set
    private var myCar: Car? = null
    private var layout: HudLayout? = null

    private var hint = ""
    private var hintTime = 0f
    private val tmp = Vector3()

    private var demo: DemoDriver? = null
    private var frameCount = 0
    private var shake = 0f
    private var demoLane = 0f
    private var capture: FrameCapture? = null

    override fun show() {
        atlas.load()
        audio.load()
        CityGenerator(map, atlas).generate()
        traffic = TrafficSystem(map, signals)
        traffic.spawn(atlas, GameConfig.CAR_COUNT)

        peds = PedestrianSystem(map, signals, GameConfig.SEED + 3)
        peds.spawn(56)
        traffic.pedestrians = peds.people

        world = WorldRenderer(map, atlas, signals, ui)
        world.cars = traffic.cars
        world.pedestrians = peds.people
        world.impacts = traffic.impacts
        hud = HudRenderer(atlas, ui, font)

        // start on the pavement beside a crossing
        player.x = map.nodeCenterX(6) - 48f
        player.y = map.nodeCenterY(5) + 48f
        player.dir = "down"
        var nudge = 0
        while (!map.walkable(player.x, player.y) && nudge++ < 40) player.y += 8f

        rig.snapTo(player.x, player.y)
        Gdx.input.inputProcessor = controls
        Gdx.input.setOnscreenKeyboardVisible(false)

        showHint("Drag to walk - press the button to get in a car", 6f)

        if (demoMode) {
            demo = DemoDriver(this)
            parkDemoCar()
        }
        if (captureDir != null) {
            capture = FrameCapture(captureDir, 0.1f, 26f)
        }
    }

    /** Puts a stationary car on the road next to the player for the demo. */
    private fun parkDemoCar() {
        val car = traffic.cars.minByOrNull { hypot(it.x - player.x, it.y - player.y) } ?: return
        car.dir = Dir.E
        car.angle = Dir.E.angle
        car.i = 6
        car.j = 5
        car.ti = 7
        car.tj = 5
        val m = ((map.world - player.y) / (map.block * map.tile)).roundToInt().coerceIn(0, map.blocks - 1)
        demoLane = map.nodeCenterY(m) - 16f
        car.x = player.x + 46f
        car.y = demoLane
        car.base = 0f
        car.speed = 0f
    }

    fun demoLaneY(): Float = demoLane

    fun playerCar(): Car? = myCar

    override fun render(delta: Float) {
        val dt = min(delta, 0.05f)
        frameCount++

        controls.tickTime(dt)
        controls.poll()
        demo?.update(dt)

        signals.update(dt)
        traffic.update(dt)
        peds.update(dt)

        if (controls.buttonTapped) {
            controls.buttonTapped = false
            if (driving) exitCar() else enterNearestCar()
        }
        if (controls.tapPending) {
            controls.tapPending = false
            onTap(controls.tapX, controls.tapY)
        }

        if (driving) updateDrive(dt) else updateWalk(dt)
        audio.updateEngine(driving, myCar?.speed ?: 0f)
        if (!driving) audio.footstep(player.frame)

        updateCamera(dt)

        Gdx.gl.glClearColor(0.10f, 0.10f, 0.15f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        batch.projectionMatrix = cam.combined
        batch.begin()
        world.render(batch, cam, player, driving)
        batch.end()

        if (hintTime > 0f) hintTime -= dt
        val hintAlpha = min(1f, hintTime)

        hud.render(
            batch, hudCam, layout ?: HudLayout(hudCam.viewportWidth, hudCam.viewportHeight),
            controls.joyActive, controls.originX, controls.originY, controls.knobX, controls.knobY,
            driving, driving || nearestCar() != null,
            if (hintTime > 0f) hint else "", hintAlpha
        )

        if (demo != null && demo!!.time > 30f) demo = null
        capture?.update(dt)
    }

    // ------------------------------------------------------------- walking

    private fun updateWalk(dt: Float) {
        val mx = controls.moveX
        val my = controls.moveY
        val m = min(1f, hypot(mx, my))
        if (m > 0.08f) {
            val nx = player.x + mx * GameConfig.PLAYER_SPEED * dt
            val ny = player.y + my * GameConfig.PLAYER_SPEED * dt
            if (map.walkable(nx, player.y)) player.x = nx
            if (map.walkable(player.x, ny)) player.y = ny
            player.dir = if (abs(mx) > abs(my)) {
                if (mx > 0) "right" else "left"
            } else {
                if (my > 0) "up" else "down"
            }
            player.anim += dt * 9f * m
            player.frame = (player.anim.toInt()) % 3
        } else {
            player.anim = 0f
            player.frame = 0
        }
        player.x = player.x.coerceIn(16f, map.world - 16f)
        player.y = player.y.coerceIn(16f, map.world - 16f)
    }

    // ------------------------------------------------------------- driving

    private fun updateDrive(dt: Float) {
        val car = myCar ?: return
        val mx = controls.moveX
        val my = controls.moveY
        val m = min(1f, hypot(mx, my))

        if (m > 0.12f) {
            val target = atan2(my, mx)
            var diff = target - car.angle
            while (diff > Math.PI) diff -= (Math.PI * 2).toFloat()
            while (diff < -Math.PI) diff += (Math.PI * 2).toFloat()
            val turn = 3.6f * dt
            car.angle += max(-turn, min(turn, diff))
            car.speed += (GameConfig.CAR_MAX_SPEED * m - car.speed) * min(1f, 2.8f * dt)
        } else {
            car.speed += (0f - car.speed) * min(1f, 4.2f * dt)
        }

        val nx = car.x + cos(car.angle) * car.speed * dt
        val ny = car.y + sin(car.angle) * car.speed * dt
        val hw = car.w * 0.42f
        val hh = car.h * 0.42f
        var personAhead = false
        for (person in peds.people) {
            val ax = person.x - car.x
            val ay = person.y - car.y
            val ahead = ax * cos(car.angle) + ay * sin(car.angle)
            val side = abs(ax * sin(car.angle) - ay * cos(car.angle))
            if (ahead > 0 && ahead < 46f && side < 24f) personAhead = true
        }
        if (personAhead) car.speed = max(0f, car.speed - 420f * dt)

        // if something already overlaps the car, push it out before driving
        val escape = traffic.penetration(car)
        if (escape != null) {
            car.x += escape[0]
            car.y += escape[1]
        }

        val stepX = car.x + cos(car.angle) * car.speed * dt
        val stepY = car.y + sin(car.angle) * car.speed * dt
        val hitCar = traffic.overlaps(stepX, stepY, car, 1f)

        if (!map.blocked(stepX, stepY, hw, hh) && !hitCar) {
            car.x = stepX
            car.y = stepY
        } else {
            // slide along whichever axis is free instead of stopping dead
            var moved = false
            if (!map.blocked(stepX, car.y, hw, hh) && !traffic.overlaps(stepX, car.y, car, 1f)) {
                car.x = stepX
                moved = true
            }
            if (!map.blocked(car.x, stepY, hw, hh) && !traffic.overlaps(car.x, stepY, car, 1f)) {
                car.y = stepY
                moved = true
            }
            if (hitCar && car.speed > 45f) {
                traffic.impacts.add(TrafficSystem.Impact((car.x + stepX) / 2f, (car.y + stepY) / 2f, 0.5f))
                shake = 0.3f
            }
            if (moved) {
                car.speed *= 0.7f
            } else {
                val push = traffic.penetration(car)
                if (push != null) {
                    car.x += push[0] * 0.8f
                    car.y += push[1] * 0.8f
                }
                car.speed *= 0.55f
                if (car.speed < 6f) car.speed = 0f
            }
        }
        val pad = 20f
        car.x = car.x.coerceIn(pad, map.world - pad)
        car.y = car.y.coerceIn(pad, map.world - pad)
        player.x = car.x
        player.y = car.y
    }

    // ------------------------------------------------------------- cars

    private fun nearestCar(range: Float = GameConfig.PLAYER_ENTER_RANGE): Car? {
        var best: Car? = null
        var bestDistance = 1e9f
        val feetY = player.y + 10f
        for (car in traffic.cars) {
            val d = hypot(car.x - player.x, car.y - feetY)
            if (d < range && d < bestDistance) {
                bestDistance = d
                best = car
            }
        }
        return best
    }

    /** Parks a car directly ahead so the recorded clip shows a real impact. */
    fun demoCollision() {
        val car = myCar ?: return
        val other = traffic.cars.firstOrNull { !it.driver && it !== car } ?: return
        other.dir = car.dir
        other.angle = car.angle
        other.x = car.x + cos(car.angle) * 78f
        other.y = car.y + sin(car.angle) * 78f
        other.base = 0f
        other.speed = 0f
    }

    /** Boxes the player's car in with two AI cars, to show it can drive out. */
    fun demoJam() {
        val car = myCar ?: return
        val others = traffic.cars.filter { !it.driver && it !== car }
        if (others.size < 2) return
        val a = others[0]
        a.dir = Dir.E
        a.angle = 0f
        a.x = car.x - 24f
        a.y = car.y - 30f
        a.base = 0f
        a.speed = 0f
        val b = others[1]
        b.dir = Dir.N
        b.angle = (Math.PI / 2).toFloat()
        b.x = car.x + 28f
        b.y = car.y - 24f
        b.base = 0f
        b.speed = 0f
    }

    /** Used by the demo driver so the recorded clip always gets a car. */
    fun demoEnterCar() {
        if (driving) return
        val car = nearestCar(240f) ?: return
        car.driver = true
        car.speed = 0f
        car.angle = car.dir.angle
        myCar = car
        driving = true
    }

    private fun enterNearestCar() {
        val car = nearestCar()
        if (car == null) {
            showHint("Walk closer to a car", 1.8f)
            return
        }
        car.driver = true
        car.speed = 0f
        car.angle = car.dir.angle
        myCar = car
        driving = true
        audio.click()
        showHint("Drag to drive - press the button to get out", 3.5f)
    }

    private fun exitCar() {
        val car = myCar ?: return
        car.driver = false
        car.speed = 0f
        driving = false
        myCar = null

        val sideX = cos(car.angle + (Math.PI / 2).toFloat())
        val sideY = sin(car.angle + (Math.PI / 2).toFloat())
        var px = car.x + sideX * 30f
        var py = car.y + sideY * 30f
        if (!map.walkable(px, py)) {
            px = car.x - sideX * 30f
            py = car.y - sideY * 30f
        }
        player.x = px.coerceIn(16f, map.world - 16f)
        player.y = py.coerceIn(16f, map.world - 16f)
        player.dir = "down"
        audio.click()
        traffic.rejoin(car)
    }

    private fun onTap(screenX: Float, screenY: Float) {
        tmp.set(screenX, screenY, 0f)
        cam.unproject(tmp)
        var best: Car? = null
        var bestDistance = 1e9f
        for (car in traffic.cars) {
            val d = hypot(car.x - tmp.x, car.y - tmp.y)
            if (d < 52f && d < bestDistance) {
                bestDistance = d
                best = car
            }
        }
        val car = best ?: return
        if (hypot(car.x - player.x, car.y - player.y) > 140f) {
            showHint("Walk closer to a car", 1.8f)
            return
        }
        if (!driving) {
            car.driver = true
            car.speed = 0f
            car.angle = car.dir.angle
            myCar = car
            driving = true
            showHint("Drag to drive - press the button to get out", 3.5f)
        }
    }

    // ------------------------------------------------------------- camera

    private fun updateCamera(dt: Float) {
        if (driving) {
            val car = myCar ?: return
            rig.follow(car.x, car.y, cos(car.angle) * 70f, sin(car.angle) * 70f, dt, map.world)
        } else {
            rig.follow(player.x, player.y, 0f, 0f, dt, map.world)
        }
        if (shake > 0f) {
            shake -= dt
            cam.position.x += ((Math.random() - 0.5) * 7f).toFloat()
            cam.position.y += ((Math.random() - 0.5) * 7f).toFloat()
            cam.update()
        }
    }

    private fun showHint(text: String, seconds: Float) {
        hint = text
        hintTime = seconds
    }

    // ------------------------------------------------------------- screen

    override fun resize(width: Int, height: Int) {
        rig.resize(width, height)
        hudCam.setToOrtho(false, width.toFloat(), height.toFloat())
        hudCam.update()
        val l = HudLayout(width.toFloat(), height.toFloat())
        layout = l
        controls.layout = l
        font.data.setScale(l.unit / 900f)
    }

    override fun pause() {}

    override fun resume() {}

    override fun hide() {}

    override fun dispose() {
        batch.dispose()
        atlas.dispose()
        ui.dispose()
        font.dispose()
        audio.dispose()
    }
}
