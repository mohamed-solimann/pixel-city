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
import com.msse.pixelcity.input.DemoDriver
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
    private var chaseLog = 0f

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
        allCars.clear()
        allCars.addAll(traffic.cars)
        allCars.addAll(police.cars)
        world.cars = allCars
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

        controls.tickTime(dt)
        controls.poll()
        demo?.update(dt)
        stuckTest?.update(dt)
        chaseDemo?.update(dt)

        signals.update(dt)
        traffic.update(dt)
        peds.update(dt)
        police.update(dt, player.x, player.y, atlas)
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

        drawOverlay(dt)

        if (demo != null && demo!!.time > 30f) demo = null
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
     * Grid driving. The car's heading is always one of four directions and its
     * body is always square to the world, so a car can never sit diagonally
     * across a lane - the pose that used to wedge the player does not exist any
     * more. Turns are clean 90 degree snaps at an intersection, and the car is
     * pulled onto the lane centre line while it drives.
     */
    private fun updateDrive(dt: Float) {
        val car = myCar ?: return
        val mx = controls.moveX
        val my = controls.moveY
        val m = min(1f, hypot(mx, my))
        val hw = car.w * 0.42f
        val hh = car.h * 0.42f

        car.angle = car.dir.angle

        var want: Dir? = null
        if (m > 0.25f) {
            want = if (abs(mx) > abs(my)) {
                if (mx > 0f) Dir.E else Dir.W
            } else {
                if (my > 0f) Dir.N else Dir.S
            }
        }

        if (want != null && want != car.dir) tryTurn(car, want)

        val target = if (want != null && want == car.dir) GameConfig.CAR_MAX_SPEED else 0f
        car.speed += (target - car.speed) * min(1f, 3.4f * dt)
        if (abs(car.speed) < 1f) car.speed = 0f

        // stay in lane: the sideways axis is pulled onto the lane centre line
        val pull = min(1f, 7f * dt)
        if (car.dir.perpendicularX) {
            car.x += (grid.laneX(car.x, car.dir) - car.x) * pull
        } else {
            car.y += (grid.laneY(car.y, car.dir) - car.y) * pull
        }

        resolveOverlaps(car, hw, hh)

        val nx = car.x + car.dir.dx * car.speed * dt
        val ny = car.y + car.dir.dy * car.speed * dt
        val other = traffic.carAt(nx, ny, car, 2f)
        if (other != null) {
            if (abs(car.speed) > 45f) crashInto(car, other)
            car.speed = 0f
        } else if (hitFurniture(car, nx, ny, hw, hh)) {
            // the pole broke; the car drives on through the space it left
            car.x = nx
            car.y = ny
        } else if (map.blocked(nx, ny, hw, hh)) {
            car.speed = 0f
        } else {
            car.x = nx
            car.y = ny
        }

        hitPeople(car, hw, hh)
        failsafe(car, want, dt)

        val pad = 20f
        car.x = car.x.coerceIn(pad, map.world - pad)
        car.y = car.y.coerceIn(pad, map.world - pad)
        player.x = car.x
        player.y = car.y
    }

    /**
     * A turn is only legal at an intersection: the car snaps onto the crossing
     * centre and then drives out on the new lane. Anywhere else the request is
     * ignored, so there is no way to end up angled between two lanes.
     */
    private fun tryTurn(car: Car, want: Dir) {
        if (want == car.dir) return
        if (car.dir.perpendicularX) {
            val j = grid.nodeY(car.y)
            val nodeY = map.nodeCenterY(j)
            if (abs(car.y - nodeY) > 54f) return
            car.y = nodeY
            car.x = map.nodeCenterX(grid.nodeX(car.x))
        } else {
            val i = grid.nodeX(car.x)
            val nodeX = map.nodeCenterX(i)
            if (abs(car.x - nodeX) > 54f) return
            car.x = nodeX
            car.y = map.nodeCenterY(grid.nodeY(car.y))
        }
        car.dir = want
        car.angle = want.angle
        car.speed = min(car.speed, 120f)
    }

    /**
     * The promise that the player is never frozen: if a direction is held and
     * the car has not moved for half a second, it is placed back on the nearest
     * lane centre. It ignores collisions, so nothing can defeat it.
     */
    private fun failsafe(car: Car, want: Dir?, dt: Float) {
        if (want == null) {
            stuckTimer = 0f
            lastMoveX = car.x
            lastMoveY = car.y
            return
        }
        if (hypot(car.x - lastMoveX, car.y - lastMoveY) > 6f) {
            stuckTimer = 0f
            lastMoveX = car.x
            lastMoveY = car.y
            return
        }
        stuckTimer += dt
        if (stuckTimer < 0.5f) return
        stuckTimer = 0f

        val laneRowY = map.nodeCenterY(grid.nodeY(car.y)) + car.dir.off
        val laneColX = map.nodeCenterX(grid.nodeX(car.x)) + car.dir.off
        // waiting behind traffic is not being stuck: only move the car when it
        // is off its lane or actually inside something solid
        val offLane = min(abs(car.y - laneRowY), abs(car.x - laneColX))
        val insideSolid = map.blocked(car.x, car.y, car.w * 0.42f, car.h * 0.42f)
        if (offLane < 2f && !insideSolid) {
            lastMoveX = car.x
            lastMoveY = car.y
            return
        }
        if (abs(car.y - laneRowY) <= abs(car.x - laneColX)) {
            car.y = laneRowY
            if (car.dir.perpendicularX) car.dir = if (want.dx < 0f) Dir.W else Dir.E
        } else {
            car.x = laneColX
            if (!car.dir.perpendicularX) car.dir = if (want.dy < 0f) Dir.S else Dir.N
        }
        car.angle = car.dir.angle
        car.speed = 0f
        resolveOverlaps(car, car.w * 0.42f, car.h * 0.42f)
        lastMoveX = car.x
        lastMoveY = car.y
        println("FAILSAFE reposition (" + car.x + "," + car.y + ") dir=" + car.dir)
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

    /** Knocks over anyone the car runs into; people nearby scatter. */
    private fun hitPeople(car: Car, hw: Float, hh: Float) {
        if (abs(car.speed) < 25f) return
        for (person in peds.people) {
            if (abs(person.x - car.x) < hw + 6f && abs(person.y - car.y) < hh + 8f) {
                peds.hit(person, car.dir.dx, car.dir.dy, abs(car.speed))
                traffic.impacts.add(TrafficSystem.Impact(person.x, person.y, 0.4f))
                peds.fleeFrom(person.x, person.y, 140f)
                police.addHeat(0.3f)
                shake = max(shake, 0.22f)
                audio.impact()
                car.speed *= 0.85f
            }
        }
    }

    /**
     * Poles, lights and hydrants break when a car hits them: the sprite and its
     * collision box go away for good, debris is left behind, and a broken
     * traffic light stops controlling its junction.
     */
    private fun hitFurniture(car: Car, nx: Float, ny: Float, hw: Float, hh: Float): Boolean {
        if (abs(car.speed) < 40f) return false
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
