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
import com.msse.pixelcity.input.ChaseDriver
import com.msse.pixelcity.input.CrashDriver
import com.msse.pixelcity.input.DemoDriver
import com.msse.pixelcity.input.FreeDriveTest
import com.msse.pixelcity.input.StuckTest
import com.msse.pixelcity.render.CameraRig
import com.msse.pixelcity.render.FrameCapture
import com.msse.pixelcity.render.HudLayout
import com.msse.pixelcity.render.HudRenderer
import com.msse.pixelcity.render.Minimap
import com.msse.pixelcity.render.UiTextures
import com.msse.pixelcity.render.WorldRenderer
import com.msse.pixelcity.world.CityGenerator
import com.msse.pixelcity.world.GridDrive
import com.msse.pixelcity.world.Prop
import com.msse.pixelcity.world.CityMap
import com.msse.pixelcity.world.PedestrianSystem
import com.msse.pixelcity.world.Police
import com.msse.pixelcity.entities.Officer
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
    private var stuckTest: StuckTest? = null
    private var chaseDemo: ChaseDriver? = null
    private var freeDrive: FreeDriveTest? = null
    private var crashDemo: CrashDriver? = null
    private var policeEnabled = true
    private var crashLog = false
    private var crashLogAt = 0f
    private var chaseLog = 0f
    private var bustedTime = 0f
    private var fpsFrames = 0
    private var fpsTime = 0f
    private var fpsValue = 0f
    private var fpsWorst = 999f
    private var fpsReport = 0f
    private var logicNanos = 0L
    private var drawNanos = 0L

    private val player = Player()
    private val grid = GridDrive(map)
    private lateinit var police: Police
    private val allCars = ArrayList<Car>()
    val debris = ArrayList<FloatArray>()
    private val cam = OrthographicCamera()
    private val hudCam = OrthographicCamera()
    private val rig = CameraRig(cam)

    private lateinit var world: WorldRenderer
    private lateinit var hud: HudRenderer
    private val font = BitmapFont()
    private val audio = GameAudio()
    private lateinit var minimap: Minimap
    private var clockMinutes = 9 * 60f
    private var prefs: com.badlogic.gdx.Preferences? = null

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

        police = Police(map, grid)
        peds = PedestrianSystem(map, signals, GameConfig.SEED + 3)
        peds.spawn(56)
        traffic.pedestrians = peds.people

        world = WorldRenderer(map, atlas, signals, ui)
        world.cars = traffic.cars
        world.pedestrians = peds.people
        world.impacts = traffic.impacts
        world.debris = debris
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
        if (System.getenv("PIXELCITY_CHASE") != null) {
            beginChaseDemo()
            chaseDemo = ChaseDriver(this)
        }
        if (System.getenv("PIXELCITY_CRASH") != null) {
            beginCrashDemo()
            crashDemo = CrashDriver(this)
        }
        if (System.getenv("PIXELCITY_FREEDRIVE") != null) {
            beginStuckRepro()
            freeDrive = FreeDriveTest(this)
        }
        if (System.getenv("PIXELCITY_STUCK") != null) {
            beginStuckRepro()
            stuckTest = StuckTest(this)
        }
        minimap = Minimap(map)
        prefs = Gdx.app.getPreferences("pixelcity")
        val sx = prefs?.getFloat("playerX", -1f) ?: -1f
        val sy = prefs?.getFloat("playerY", -1f) ?: -1f
        if (sx > 0f && sy > 0f && map.walkable(sx, sy)) {
            player.x = sx
            player.y = sy
            rig.snapTo(player.x, player.y)
        }
        clockMinutes = prefs?.getFloat("clock", 9 * 60f) ?: (9 * 60f)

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

    fun testCar(): Car? = myCar

    /** Places the car facing a traffic light, with another car beyond it. */
    private fun beginCrashDemo() {
        // the clip is about the crash and the pole: keep the police out of it
        policeEnabled = false
        police.clear()
        val mine = traffic.cars.firstOrNull() ?: return
        var pole: com.badlogic.gdx.math.Rectangle? = null
        var best = 1e9f
        val px = map.nodeCenterX(6)
        val py = map.nodeCenterY(5)
        for (r in map.solids) {
            val p = propFor(r) ?: continue
            if (!BREAKABLE.contains(p.sprite)) continue
            val d = hypot(r.x + r.width / 2f - px, r.y + r.height / 2f - py)
            if (d < best) {
                best = d
                pole = r
            }
        }
        val target = pole
        val tx = if (target != null) target.x + target.width / 2f else px
        val ty = if (target != null) target.y + target.height / 2f else py
        mine.driver = true
        mine.angle = (Math.PI / 2).toFloat()
        mine.dir = Dir.N
        mine.x = tx
        mine.y = ty - 6f
        mine.speed = 150f
        myCar = mine
        driving = true
        rig.snapTo(mine.x, mine.y)
        val other = traffic.cars.firstOrNull { it !== mine }
        if (other != null) {
            other.dir = Dir.N
            other.angle = Dir.N.angle
            other.x = tx
            other.y = ty + 130f
            other.speed = 0f
            other.bump = 30f
        }
        println("CRASH demo pole=(" + tx + "," + ty + ") car=(" + mine.x + "," + mine.y + ")")
        crashLog = true
    }

    /**
     * The GTA-2 demo: the player drives along a lane with people in the road,
     * knocks them over, and the police come after the heat rises.
     */
    private fun beginChaseDemo() {
        val mine = traffic.cars.firstOrNull() ?: return
        val laneY = map.nodeCenterY(5) - 16f
        mine.driver = true
        mine.dir = Dir.E
        mine.angle = Dir.E.angle
        mine.x = map.nodeCenterX(4) + 40f
        mine.y = laneY
        mine.speed = 0f
        myCar = mine
        driving = true
        rig.snapTo(mine.x, mine.y)
        // people standing in the lane ahead
        var k = 0
        for (person in peds.people) {
            if (k >= 3) break
            person.x = mine.x + 140f + k * 70f
            person.y = laneY + (k - 1) * 10f
            person.hasTarget = false
            person.dwell = 30f
            k++
        }
        var orphans = 0
        for (r in map.solids) {
            if (propFor(r) == null) orphans++
        }
        println("AUDIT solids=" + map.solids.size + " orphans=" + orphans +
            " props=" + map.props.size)
        println("CHASE demo car=(" + mine.x + "," + mine.y + ") lane=" + laneY)
    }

    /**
     * His exact pose from the report: the player's car diagonal on a crossing,
     * body over a traffic light pole, with a yellow car boxed in beside it.
     * Grid driving squares the car up on the first frame and drives it out.
     */
    private fun beginStuckRepro() {
        val cx = map.nodeCenterX(6)
        val cy = map.nodeCenterY(5)
        var pole: com.badlogic.gdx.math.Rectangle? = null
        var best = 1e9f
        for (r in map.solids) {
            val d = hypot(r.x + r.width / 2f - cx, r.y + r.height / 2f - cy)
            if (d < best) {
                best = d
                pole = r
            }
        }
        val mine = traffic.cars.firstOrNull() ?: return
        mine.driver = true
        mine.speed = 0f
        mine.angle = (Math.PI / 4).toFloat()
        mine.dir = Dir.E
        mine.x = cx - 24f
        mine.y = cy + 42f
        if (pole != null) {
            mine.x = pole.x + pole.width / 2f + 4f
            mine.y = pole.y + pole.height / 2f + 2f
        }
        myCar = mine
        driving = true
        val yellow = traffic.cars.firstOrNull { it !== mine && it.sprite == "car_yellow" }
            ?: traffic.cars.firstOrNull { it !== mine }
        // isolate the physics test: only the player's car and the yellow one
        val keep = ArrayList<Car>()
        keep.add(mine)
        if (yellow != null) keep.add(yellow)
        traffic.cars.clear()
        traffic.cars.addAll(keep)
        if (yellow != null) {
            yellow.driver = false
            yellow.dir = Dir.E
            yellow.angle = Dir.E.angle
            yellow.x = mine.x - 84f
            yellow.y = mine.y - 58f
            yellow.speed = 0f
            yellow.bump = 3f
        }
        println("STUCK repro car=(" + mine.x + "," + mine.y + ") angle=" + mine.angle + " pole=" + pole)
    }

    override fun render(delta: Float) {
        val dt = min(delta, 0.05f)
        frameCount++
        fpsFrames++
        fpsTime += delta
        fpsReport += delta
        if (fpsReport >= 5f) {
            fpsValue = fpsFrames / fpsTime
            fpsWorst = min(fpsWorst, fpsValue)
            val logicAvg = if (fpsFrames > 0) logicNanos / fpsFrames / 1000000f else 0f
            val drawAvg = if (fpsFrames > 0) drawNanos / fpsFrames / 1000000f else 0f
            println("PERF fps=" + fpsValue + " worst5s=" + fpsWorst +
                " logicMs=" + logicAvg + " drawMs=" + drawAvg +
                " cars=" + traffic.cars.size + " police=" + police.cars.size + " peds=" + peds.people.size)
            fpsFrames = 0
            fpsTime = 0f
            fpsReport = 0f
            logicNanos = 0L
            drawNanos = 0L
        }

        controls.tickTime(dt)
        controls.poll()
        demo?.update(dt)
        stuckTest?.update(dt)
        chaseDemo?.update(dt)
        freeDrive?.update(dt)
        crashDemo?.update(dt)

        val tLogic = System.nanoTime()
        signals.update(dt)
        traffic.update(dt)
        peds.update(dt)
        val heading = if (driving) myCar?.angle ?: 0f else when (player.dir) {
            "up" -> (Math.PI / 2).toFloat()
            "down" -> (-Math.PI / 2).toFloat()
            "left" -> Math.PI.toFloat()
            else -> 0f
        }
        if (policeEnabled) police.update(dt, player.x, player.y, heading, driving, atlas) { arrest() }
        if (System.getenv("PIXELCITY_CHASE") != null) {
            chaseLog += dt
            if (chaseLog > 1f) {
                chaseLog = 0f
                var near = 9999f
                for (p in police.cars) near = min(near, hypot(p.x - player.x, p.y - player.y))
                println("CHASE police=" + police.cars.size + " level=" + police.level +
                    " nearest=" + near + " heat=" + police.heat)
            }
        }
        if (driving) checkPoliceContact()

        if (controls.buttonTapped) {
            controls.buttonTapped = false
            if (driving) exitCar() else enterNearestCar()
        }
        if (controls.muteTapped) {
            controls.muteTapped = false
            audio.toggleMute()
        }
        if (controls.tapPending) {
            controls.tapPending = false
            onTap(controls.tapX, controls.tapY)
        }

        if (driving) updateDrive(dt) else updateWalk(dt)
        logicNanos += System.nanoTime() - tLogic
        var nearestPolice = 9999f
        for (p in police.cars) nearestPolice = min(nearestPolice, hypot(p.x - player.x, p.y - player.y))
        audio.updateSiren(nearestPolice, police.level)
        audio.updateEngine(driving, myCar?.speed ?: 0f)
        if (!driving) audio.footstep(player.frame)

        updateCamera(dt)

        val tDraw = System.nanoTime()
        Gdx.gl.glClearColor(0.10f, 0.10f, 0.15f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        allCars.clear()
        allCars.addAll(traffic.cars)
        allCars.addAll(police.cars)
        world.cars = allCars
        world.officers = police.officers
        world.shots = police.shots

        batch.projectionMatrix = cam.combined
        batch.begin()
        world.render(batch, cam, player, driving)
        batch.end()

        if (bustedTime > 0f) bustedTime -= dt
        if (hintTime > 0f) hintTime -= dt
        val hintAlpha = min(1f, hintTime)

        hud.render(
            batch, hudCam, layout ?: HudLayout(hudCam.viewportWidth, hudCam.viewportHeight),
            controls.joyActive, controls.originX, controls.originY, controls.knobX, controls.knobY,
            driving, driving || nearestCar() != null,
            if (hintTime > 0f) hint else "", hintAlpha
        )

        drawOverlay(dt)

        if (demo != null && demo!!.time > 30f) demo = null
        drawNanos += System.nanoTime() - tDraw
        capture?.update(dt)
    }

    /** Minimap, clock and the mute toggle, drawn on top of the HUD. */
    private fun drawOverlay(dt: Float) {
        val l = layout ?: return
        clockMinutes += dt * 60f
        if (clockMinutes > 24f * 60f) clockMinutes -= 24f * 60f

        batch.projectionMatrix = hudCam.combined
        batch.begin()

        val edge = l.unit * 0.26f
        minimap.draw(
            batch, ui,
            l.unit * 0.06f, hudCam.viewportHeight - l.unit * 0.06f - edge, edge,
            player.x, player.y, 0f, driving
        )

        val hours = (clockMinutes / 60f).toInt()
        val minutes = (clockMinutes % 60f).toInt()
        val label = (if (hours < 10) "0$hours" else "$hours") + ":" + (if (minutes < 10) "0$minutes" else "$minutes")
        font.data.setScale(l.unit / 900f * 1.6f)
        font.color = Color(0.97f, 0.96f, 1f, 0.95f)
        font.draw(batch, label, hudCam.viewportWidth - l.unit * 0.26f, hudCam.viewportHeight - l.unit * 0.06f)

        if (fpsValue > 0f) {
            font.data.setScale(l.unit / 900f * 1.1f)
            font.color = Color(0.86f, 0.90f, 0.95f, 0.75f)
            font.draw(batch, fpsValue.toInt().toString() + " fps", hudCam.viewportWidth - l.unit * 0.26f,
                hudCam.viewportHeight - l.unit * 0.155f)
        }

        // wanted level: one red square per star, in the spirit of GTA 2
        val stars = police.level
        if (stars > 0) {
            val size = l.unit * 0.022f
            for (k in 0 until stars) {
                batch.setColor(0.95f, 0.28f, 0.25f, 0.95f)
                batch.draw(
                    ui.pixel,
                    hudCam.viewportWidth - l.unit * 0.26f - (k + 1) * (size * 1.8f),
                    hudCam.viewportHeight - l.unit * 0.115f,
                    size, size
                )
            }
            batch.setColor(Color.WHITE)
        }

        // mute toggle
        batch.setColor(if (audio.muted) Color(0.85f, 0.35f, 0.35f, 0.9f) else Color(0.2f, 0.22f, 0.3f, 0.85f))
        batch.draw(ui.disc, l.muteX - l.muteRadius, l.muteY - l.muteRadius, l.muteRadius * 2f, l.muteRadius * 2f)
        batch.setColor(1f, 1f, 1f, 0.9f)
        if (audio.muted) {
            batch.draw(ui.pixel, l.muteX - l.muteRadius * 0.5f, l.muteY - l.muteRadius * 0.12f, l.muteRadius, l.muteRadius * 0.24f)
        } else {
            batch.draw(ui.disc, l.muteX - l.muteRadius * 0.35f, l.muteY - l.muteRadius * 0.35f, l.muteRadius * 0.7f, l.muteRadius * 0.7f)
        }
        batch.setColor(Color.WHITE)
        batch.end()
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

    private var stuckTimer = 0f
    private var lastMoveX = 0f
    private var lastMoveY = 0f

    /**
     * Free steering, the way a top-down car game should feel.
     *
     * Point the stick where you want to go and the car turns toward it and
     * drives; pull the stick behind the car and it brakes and reverses. There is
     * no heading lock and no lane lock, so the car can turn to any angle, drive
     * on the pavement and the grass, and come back out.
     *
     * The old wedge is handled by separation instead of restriction: the move is
     * split per axis so a blocked axis slides instead of stopping the car, any
     * overlap is pushed out every frame, and if the car still cannot move with
     * the stick held it is lifted out.
     */
    private fun updateDrive(dt: Float) {
        val car = myCar ?: return
        val mx = controls.moveX
        val my = controls.moveY
        val m = min(1f, hypot(mx, my))
        val hw = car.w * 0.42f
        val hh = car.h * 0.42f

        var throttle = 0f
        if (m > 0.12f) {
            val want = atan2(my, mx)
            var diff = want - car.angle
            while (diff > Math.PI) diff -= (Math.PI * 2).toFloat()
            while (diff < -Math.PI) diff += (Math.PI * 2).toFloat()
            // stick behind the car: back up instead of spinning round
            val reversing = abs(diff) > 1.45f
            var turnTo = diff
            if (reversing) {
                turnTo = if (diff > 0f) diff - (Math.PI * 2).toFloat() else diff + (Math.PI * 2).toFloat()
            }
            val rate = (if (reversing) 3.0f else 3.8f) * dt
            car.angle += max(-rate, min(rate, turnTo))
            throttle = if (reversing) -m * 0.62f else m
        }

        val targetSpeed = throttle * GameConfig.CAR_MAX_SPEED
        // braking is quicker than accelerating, so pulling back stops you first
        val opposite = (targetSpeed > 0f && car.speed < -1f) || (targetSpeed < 0f && car.speed > 1f)
        val rate = if (opposite) 7.5f else if (throttle == 0f) 5.0f else 2.4f
        car.speed += (targetSpeed - car.speed) * min(1f, rate * dt)
        if (abs(car.speed) < 1.5f) car.speed = 0f

        resolveOverlaps(car, hw, hh)

        val vx = cos(car.angle) * car.speed * dt
        val vy = sin(car.angle) * car.speed * dt

        // a crash is a hit, not a wall
        hitFurniture(car, car.x + vx, car.y + vy, hw, hh)
        val other = traffic.carAt(car.x + vx, car.y + vy, car, 2f)
        if (other != null && abs(car.speed) > 45f) {
            crashInto(car, other)
        } else {
            var moved = false
            // separate the axes: a blocked axis slides instead of stopping dead
            if (!map.blockedObb(car.x + vx, car.y, hw, hh, car.angle) &&
                traffic.carAt(car.x + vx, car.y, car, 2f) == null
            ) {
                car.x += vx
                moved = true
            }
            if (!map.blockedObb(car.x, car.y + vy, hw, hh, car.angle) &&
                traffic.carAt(car.x, car.y + vy, car, 2f) == null
            ) {
                car.y += vy
                moved = true
            }
            if (!moved && abs(car.speed) > 20f) {
                // scuffed along a wall: keep most of the speed so it can pull away
                car.speed *= 0.55f
                if (!map.blockedObb(car.x + vx * 0.5f, car.y, hw, hh, car.angle)) car.x += vx * 0.5f
                else if (!map.blockedObb(car.x, car.y + vy * 0.5f, hw, hh, car.angle)) car.y += vy * 0.5f
            }
        }

        if (crashLog) {
            crashLogAt += dt
            if (crashLogAt > 0.5f) {
                crashLogAt = 0f
                println("CRASHLOG pos=(" + car.x + "," + car.y + ") speed=" + car.speed + " angle=" + car.angle)
            }
        }
        hitPeople(car, hw, hh)
        unstick(car, m, dt)

        val pad = 16f
        car.x = car.x.coerceIn(pad, map.world - pad)
        car.y = car.y.coerceIn(pad, map.world - pad)
        player.x = car.x
        player.y = car.y
    }

    /**
     * Never frozen, without taking the wheel away: if the stick is held and the
     * car has not moved for half a second it is pushed out of whatever holds it,
     * and if that fails it is lifted to the nearest clear spot around it.
     */
    private fun unstick(car: Car, m: Float, dt: Float) {
        if (m < 0.12f) {
            stuckTimer = 0f
            lastMoveX = car.x
            lastMoveY = car.y
            return
        }
        if (hypot(car.x - lastMoveX, car.y - lastMoveY) > 4f) {
            stuckTimer = 0f
            lastMoveX = car.x
            lastMoveY = car.y
            return
        }
        stuckTimer += dt
        val hw = car.w * 0.42f
        val hh = car.h * 0.42f
        val push = map.pushOutObb(car.x, car.y, hw, hh, car.angle)
        // being inside something is a real wedge: fix it at once. Nose-on to a
        // wall is not - that is the player holding the throttle at a building,
        // so give it a moment before stepping in.
        if (push == null && stuckTimer < 1.2f) return
        stuckTimer = 0f

        if (push != null) {
            car.x += push[0] * 1.6f
            car.y += push[1] * 1.6f
        } else {
            // walk outwards in eight directions and take the first clear spot
            val step = 10f
            var found = false
            for (k in 0 until 8) {
                val a = k * (Math.PI / 4).toFloat()
                val nx = car.x + cos(a) * step
                val ny = car.y + sin(a) * step
                if (!map.blockedObb(nx, ny, hw, hh, car.angle)) {
                    car.x = nx
                    car.y = ny
                    found = true
                    break
                }
            }
            if (!found) {
                car.x += cos(car.angle + (Math.PI / 2).toFloat()) * 6f
                car.y += sin(car.angle + (Math.PI / 2).toFloat()) * 6f
            }
        }
        car.speed = 0f
        lastMoveX = car.x
        lastMoveY = car.y
        println("UNSTICK (" + car.x + "," + car.y + ")")
    }

    /** A crash, not a wall: the struck car is knocked on, the player bounces back. */
    private fun crashInto(car: Car, other: Car) {
        val dx = other.x - car.x
        val dy = other.y - car.y
        val len = max(0.01f, hypot(dx, dy))
        other.x += other.dir.dx * 10f
        other.y += other.dir.dy * 10f
        other.speed = 0f
        other.bump = 0.55f
        other.still = 0f
        car.speed = -min(70f, abs(car.speed) * 0.35f)
        car.x -= dx / len * 4f
        car.y -= dy / len * 4f
        traffic.impacts.add(TrafficSystem.Impact((car.x + other.x) / 2f, (car.y + other.y) / 2f, 0.5f))
        shake = max(shake, 0.35f)
        audio.impact()
        if (!other.police) police.addHeat(0.12f)
    }

    /**
     * Knocks over anyone the car runs into. The body is thrown along the car's
     * heading and lands; at speed it is fatal and the body stays where it fell.
     * The screen shakes once per victim, never again while they lie there.
     */
    private fun hitPeople(car: Car, hw: Float, hh: Float) {
        if (abs(car.speed) < 20f) return
        for (person in peds.people) {
            if (person.dead || person.knock > 0f || person.down > 0f) continue
            if (abs(person.x - car.x) > hw + 6f || abs(person.y - car.y) > hh + 8f) continue
            val speed = abs(car.speed)
            peds.hit(person, cos(car.angle), sin(car.angle), speed)
            traffic.impacts.add(TrafficSystem.Impact(person.x, person.y, 0.4f))
            peds.fleeFrom(person.x, person.y, 150f)
            police.addHeat(if (speed > 120f) 0.45f else 0.3f)
            shake = max(shake, 0.18f)
            audio.impact()
            car.speed *= 0.88f
        }
    }

    /**
     * Poles, lights and hydrants break when a car hits them: the sprite and its
     * collision box go away for good, debris is left behind, and a broken
     * traffic light stops controlling its junction.
     */
    private fun hitFurniture(car: Car, nx: Float, ny: Float, hw: Float, hh: Float): Boolean {
        if (abs(car.speed) < 30f) return false
        var broke = false
        val hit = ArrayList<com.badlogic.gdx.math.Rectangle>()
        for (r in map.solids) {
            if (nx + hw > r.x && nx - hw < r.x + r.width && ny + hh > r.y && ny - hh < r.y + r.height) hit.add(r)
        }
        for (r in hit) {
            val prop = propFor(r) ?: continue
            if (!BREAKABLE.contains(prop.sprite)) continue
            map.removeSolid(r)
            map.props.remove(prop)
            if (prop.signalI >= 0) signals.breakLight(prop.signalI, prop.signalJ)
            debris.add(floatArrayOf(r.x + r.width / 2f, r.y + r.height / 2f, (prop.sprite.length % 3).toFloat()))
            println("BROKEN " + prop.sprite + " at (" + (r.x + r.width / 2f) + "," + (r.y + r.height / 2f) + ")")
            police.addHeat(0.2f)
            shake = max(shake, 0.25f)
            audio.impact()
            broke = true
        }
        return broke
    }

    private fun propFor(r: com.badlogic.gdx.math.Rectangle): Prop? {
        var best: Prop? = null
        var bestDistance = 30f
        for (p in map.props) {
            val d = hypot(
                p.x + p.w / 2f - (r.x + r.width / 2f),
                p.y + p.h * 0.3f - (r.y + r.height / 2f)
            )
            if (d < bestDistance) {
                bestDistance = d
                best = p
            }
        }
        return best
    }

    /** An officer reached the player: busted, heat cleared, back on the pavement. */
    private fun arrest() {
        if (bustedTime > 0f) return
        bustedTime = 2.2f
        val car = myCar
        if (car != null) {
            car.driver = false
            car.speed = 0f
            traffic.rejoin(car)
            driving = false
            myCar = null
        }
        police.clear()
        var px = player.x
        var py = player.y
        var guard = 0
        while (!map.walkable(px, py) && guard++ < 60) {
            px += 8f
        }
        player.x = px.coerceIn(16f, map.world - 16f)
        player.y = py.coerceIn(16f, map.world - 16f)
        rig.snapTo(player.x, player.y)
        showHint("BUSTED - the police got you", 2.5f)
        audio.click()
    }

    /** A police car touching the player's car is a hit: both bounce, heat rises. */
    private fun checkPoliceContact() {
        val car = myCar ?: return
        for (p in police.cars) {
            if (abs(p.x - car.x) > 34f || abs(p.y - car.y) > 30f) continue
            if (abs(car.speed) < 40f) continue
            crashInto(car, p)
            police.addHeat(0.05f)
            break
        }
    }

    /**
     * Pushes the car out of everything it overlaps: map solids first, then other
     * cars, twice, so being shoved out of one thing cannot leave it inside
     * another. Called every frame while driving.
     */
    private fun resolveOverlaps(car: Car, hw: Float, hh: Float) {
        repeat(2) {
            var moved = false
            val wall = map.pushOutObb(car.x, car.y, hw, hh, car.angle)
            if (wall != null) {
                car.x += wall[0]
                car.y += wall[1]
                moved = true
            }
            val other = traffic.penetration(car)
            if (other != null) {
                car.x += other[0]
                car.y += other[1]
                moved = true
            }
            if (!moved) return
        }
    }

    companion object {
        private val BREAKABLE = setOf("traffic_light", "streetlight_a", "hydrant_a", "bin_a")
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
        resolveOverlaps(car, car.w * 0.42f, car.h * 0.42f)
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
        resolveOverlaps(car, car.w * 0.42f, car.h * 0.42f)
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
            resolveOverlaps(car, car.w * 0.42f, car.h * 0.42f)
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

    override fun pause() {
        saveState()
    }

    private fun saveState() {
        val p = prefs ?: return
        p.putFloat("playerX", player.x)
        p.putFloat("playerY", player.y)
        p.putFloat("clock", clockMinutes)
        p.flush()
    }

    override fun resume() {}

    override fun hide() {}

    override fun dispose() {
        saveState()
        minimap.dispose()
        batch.dispose()
        atlas.dispose()
        ui.dispose()
        font.dispose()
        audio.dispose()
    }
}
