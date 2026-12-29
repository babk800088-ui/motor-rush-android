extends Node3D

const LANES := [-3.6, 0.0, 3.6]
const ROAD_LENGTH := 180.0
const SEGMENT_LENGTH := 30.0

var rng := RandomNumberGenerator.new()
var bike: Node3D
var camera: Camera3D
var road_segments: Array[Node3D] = []
var scenery: Array[Node3D] = []
var traffic: Array[Node3D] = []
var ui: CanvasLayer
var score_label: Label
var coin_label: Label
var speed_label: Label
var message_label: Label
var start_button: Button
var left_button: Button
var right_button: Button
var boost_button: Button
var pause_button: Button
var lane := 1
var target_x := 0.0
var speed := 12.0
var boost_left := 0.0
var distance := 0.0
var score := 0
var coins := 0
var best := 0
var running := false
var crashed := false
var spawn_timer := 1.0
var scenery_timer := 0.0
var steering := 0.0
var lean := 0.0
var elapsed := 0.0
var camera_yaw := 0.0
var camera_pitch := 0.24
var camera_dragging := false
var engine_player: AudioStreamPlayer
var engine_stream: AudioStreamGenerator
var engine_phase := 0.0
var engine_level := 0.0
var crash_sound_left := 0.0

func _ready() -> void:
	rng.randomize()
	_make_world()
	_make_engine_audio()
	_make_bike()
	_make_camera()
	_make_ui()
	_set_menu()

func _make_engine_audio() -> void:
	engine_stream = AudioStreamGenerator.new()
	engine_stream.mix_rate = 22050.0
	engine_stream.buffer_length = 0.18
	engine_player = AudioStreamPlayer.new()
	engine_player.stream = engine_stream
	engine_player.volume_db = -8.0
	add_child(engine_player)
	engine_player.play()

func _update_engine_audio(delta: float) -> void:
	if engine_player == null or not engine_player.playing:
		return
	var playback := engine_player.get_stream_playback() as AudioStreamGeneratorPlayback
	if playback == null:
		return
	var frames: int = mini(playback.get_frames_available(), 1024)
	if frames <= 0:
		return
	var sample_rate := engine_stream.mix_rate
	var target_level := 0.62 if running else 0.12
	engine_level = move_toward(engine_level, target_level, delta * 1.8)
	var rpm_pitch := 38.0 + (speed * 7.0 if running else 8.0)
	if boost_left > 0.0 and running:
		rpm_pitch *= 1.22
	var buffer := PackedVector2Array()
	buffer.resize(frames)
	for i in range(frames):
		var phase_step := TAU * rpm_pitch / sample_rate
		engine_phase = fmod(engine_phase + phase_step, TAU)
		var pulse := sin(engine_phase) * 0.42 + sin(engine_phase * 2.0) * 0.19 + sin(engine_phase * 3.0) * 0.09 + sin(engine_phase * 5.0) * 0.035
		var grit := rng.randf_range(-0.035, 0.035) * (0.25 + engine_level)
		var impact := 0.0
		if crash_sound_left > 0.0:
			impact = rng.randf_range(-0.8, 0.8) * minf(crash_sound_left * 3.5, 1.0)
			crash_sound_left = maxf(0.0, crash_sound_left - 1.0 / sample_rate)
		var sample := clampf((pulse + grit + impact) * engine_level, -0.9, 0.9)
		buffer[i] = Vector2(sample, sample * 0.96)
	playback.push_buffer(buffer)

func _mat(color: Color, rough := 0.8, metal := 0.0) -> StandardMaterial3D:
	var m := StandardMaterial3D.new()
	m.albedo_color = color
	m.roughness = rough
	m.metallic = metal
	return m

func _box(parent: Node3D, size: Vector3, pos: Vector3, color: Color) -> MeshInstance3D:
	var mesh := BoxMesh.new()
	mesh.size = size
	var item := MeshInstance3D.new()
	item.mesh = mesh
	item.position = pos
	item.material_override = _mat(color)
	parent.add_child(item)
	return item

func _cylinder(parent: Node3D, radius: float, height: float, pos: Vector3, color: Color, rotate_x := 0.0) -> MeshInstance3D:
	var mesh := CylinderMesh.new()
	mesh.top_radius = radius
	mesh.bottom_radius = radius
	mesh.height = height
	mesh.radial_segments = 12
	var item := MeshInstance3D.new()
	item.mesh = mesh
	item.position = pos
	item.rotation.x = rotate_x
	item.material_override = _mat(color, 0.55, 0.15)
	parent.add_child(item)
	return item

func _make_world() -> void:
	var world := WorldEnvironment.new()
	var env := Environment.new()
	env.background_mode = Environment.BG_COLOR
	env.background_color = Color(0.35, 0.62, 0.82)
	env.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	env.ambient_light_color = Color(0.72, 0.78, 0.86)
	env.ambient_light_energy = 0.8
	env.tonemap_mode = Environment.TONE_MAPPER_FILMIC
	world.environment = env
	add_child(world)
	var sun := DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-48, -28, 0)
	sun.light_energy = 1.35
	sun.shadow_enabled = false
	add_child(sun)
	var ground := _box(self, Vector3(180, 0.5, 230), Vector3(0, -0.55, -78), Color(0.19, 0.38, 0.16))
	ground.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	for i in range(6):
		var seg := Node3D.new()
		seg.position.z = -i * SEGMENT_LENGTH
		add_child(seg)
		_box(seg, Vector3(13.2, 0.28, SEGMENT_LENGTH + 0.2), Vector3(0, -0.12, -SEGMENT_LENGTH / 2), Color(0.12, 0.13, 0.15))
		_box(seg, Vector3(0.18, 0.04, SEGMENT_LENGTH), Vector3(-6.25, 0.05, -SEGMENT_LENGTH / 2), Color(0.95, 0.82, 0.32))
		_box(seg, Vector3(0.18, 0.04, SEGMENT_LENGTH), Vector3(6.25, 0.05, -SEGMENT_LENGTH / 2), Color(0.95, 0.82, 0.32))
		for x in [-1.8, 1.8]:
			for z in [-5.0, -15.0, -25.0]:
				_box(seg, Vector3(0.12, 0.035, 4.0), Vector3(x, 0.06, z), Color(0.82, 0.84, 0.86))
		# Lightweight roadside rails and reflective posts.
		for side in [-1.0, 1.0]:
			_box(seg, Vector3(0.22, 0.48, SEGMENT_LENGTH), Vector3(side * 7.15, 0.35, -SEGMENT_LENGTH / 2), Color(0.34, 0.37, 0.4))
			for z in [-3.0, -9.0, -15.0, -21.0, -27.0]:
				_box(seg, Vector3(0.3, 0.65, 0.22), Vector3(side * 7.15, 0.7, z), Color(0.95, 0.48, 0.08))
		road_segments.append(seg)
	for i in range(18):
		_make_tree(Vector3(rng.randf_range(-24, -10), 0, rng.randf_range(-170, 15)))
		_make_tree(Vector3(rng.randf_range(10, 24), 0, rng.randf_range(-170, 15)))

func _make_tree(pos: Vector3) -> void:
	var tree := Node3D.new()
	tree.position = pos
	add_child(tree)
	var trunk_h := rng.randf_range(2.0, 3.5)
	_cylinder(tree, 0.22, trunk_h, Vector3(0, trunk_h / 2, 0), Color(0.28, 0.16, 0.08))
	var crown := MeshInstance3D.new()
	var mesh := SphereMesh.new()
	mesh.radius = rng.randf_range(1.0, 1.7)
	mesh.height = mesh.radius * 1.8
	crown.mesh = mesh
	crown.position.y = trunk_h + 0.8
	crown.material_override = _mat(Color(0.12, rng.randf_range(0.28, 0.48), 0.12))
	tree.add_child(crown)
	scenery.append(tree)

func _make_bike() -> void:
	bike = Node3D.new()
	bike.position = Vector3(0, 0.15, 2.0)
	add_child(bike)
	var model_scene := load("res://forest_rider.glb") as PackedScene
	if model_scene != null:
		var model := model_scene.instantiate() as Node3D
		if model != null:
			# The imported model is centered at its origin; rotate its long axis
			# onto the road and lift its wheels onto the road surface.
			model.rotation.y = -PI / 2.0
			model.position.y = 0.74
			model.scale = Vector3.ONE
			bike.add_child(model)
			return
	push_warning("forest_rider.glb could not be loaded; using the fallback bike.")
	var frame := Node3D.new()
	bike.add_child(frame)
	var tire := _mat(Color(0.025, 0.03, 0.04), 0.9)
	for z in [-1.15, 1.1]:
		var wheel := _cylinder(frame, 0.53, 0.24, Vector3(0, 0.58, z), Color(0.025, 0.03, 0.04), PI / 2)
		wheel.material_override = tire
		_cylinder(frame, 0.25, 0.255, Vector3(0, 0.58, z), Color(0.55, 0.58, 0.62), PI / 2)
	_box(frame, Vector3(0.62, 0.42, 1.45), Vector3(0, 1.13, -0.05), Color(0.82, 0.08, 0.055))
	_box(frame, Vector3(0.48, 0.2, 0.72), Vector3(0, 1.43, -0.18), Color(0.06, 0.07, 0.09))
	_box(frame, Vector3(0.42, 0.38, 0.55), Vector3(0, 1.0, 0.75), Color(0.72, 0.74, 0.78))
	_box(frame, Vector3(0.18, 0.75, 0.2), Vector3(0, 1.05, -0.9), Color(0.68, 0.7, 0.74))
	_box(frame, Vector3(1.35, 0.08, 0.12), Vector3(0, 1.65, -0.88), Color(0.13, 0.14, 0.16))
	_box(frame, Vector3(0.32, 0.15, 0.16), Vector3(0, 1.43, -0.95), Color(1.0, 0.86, 0.42))
	_box(frame, Vector3(0.22, 0.13, 0.12), Vector3(0, 1.1, 1.02), Color(0.9, 0.02, 0.02))
	var rider := _box(frame, Vector3(0.55, 0.75, 0.42), Vector3(0, 1.92, 0.05), Color(0.035, 0.08, 0.14))
	rider.rotation.x = -0.22
	var helmet := MeshInstance3D.new()
	var sphere := SphereMesh.new()
	sphere.radius = 0.32
	sphere.height = 0.62
	helmet.mesh = sphere
	helmet.position = Vector3(0, 2.42, -0.22)
	helmet.material_override = _mat(Color(0.95, 0.63, 0.08), 0.25, 0.25)
	frame.add_child(helmet)

func _make_camera() -> void:
	camera = Camera3D.new()
	camera.position = Vector3(0, 4.8, 8.5)
	camera.rotation_degrees = Vector3(-17, 0, 0)
	camera.fov = 62
	add_child(camera)
	camera.current = true
	_update_orbit_camera()

func _make_ui() -> void:
	ui = CanvasLayer.new()
	add_child(ui)
	var panel := ColorRect.new()
	panel.color = Color(0.015, 0.025, 0.04, 0.68)
	panel.position = Vector2(18, 16)
	panel.size = Vector2(420, 76)
	ui.add_child(panel)
	score_label = _label("امتیاز ۰", 34, Vector2(35, 24), Vector2(175, 46), 25)
	coin_label = _label("سکه ۰", 215, Vector2(235, 24), Vector2(170, 46), 25)
	speed_label = _label("سرعت ۰", 34, Vector2(35, 61), Vector2(260, 34), 17)
	message_label = _label("", 0, Vector2(0, 125), Vector2(1280, 130), 34)
	message_label.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	message_label.add_theme_color_override("font_color", Color(1, 0.9, 0.55))
	left_button = _button("◀", Vector2(28, 575), Vector2(120, 110), _left)
	right_button = _button("▶", Vector2(160, 575), Vector2(120, 110), _right)
	boost_button = _button("توربو", Vector2(1085, 575), Vector2(165, 110), _boost)
	pause_button = _button("Ⅱ", Vector2(1150, 20), Vector2(100, 70), _pause)
	start_button = _button("شروع مسابقه", Vector2(470, 440), Vector2(340, 92), _start)
	start_button.add_theme_font_size_override("font_size", 28)
	_set_play_controls(false)

func _label(text: String, _unused: int, pos: Vector2, size: Vector2, font_size: int) -> Label:
	var l := Label.new()
	l.text = text
	l.position = pos
	l.size = size
	l.add_theme_font_size_override("font_size", font_size)
	l.add_theme_color_override("font_color", Color.WHITE)
	ui.add_child(l)
	return l

func _button(caption: String, pos: Vector2, size: Vector2, action: Callable) -> Button:
	var b := Button.new()
	b.text = caption
	b.position = pos
	b.size = size
	b.add_theme_font_size_override("font_size", 25)
	b.add_theme_color_override("font_color", Color.WHITE)
	var style := StyleBoxFlat.new()
	style.bg_color = Color(0.035, 0.09, 0.14, 0.86)
	style.border_color = Color(0.98, 0.68, 0.12)
	style.set_border_width_all(2)
	style.set_corner_radius_all(18)
	b.add_theme_stylebox_override("normal", style)
	b.add_theme_stylebox_override("pressed", style)
	b.pressed.connect(action)
	ui.add_child(b)
	return b

func _set_play_controls(active: bool) -> void:
	left_button.visible = active
	right_button.visible = active
	boost_button.visible = active
	pause_button.visible = active

func _set_menu() -> void:
	running = false
	message_label.text = "MOTOR RUSH 3D\nمسابقه خیابانی"
	start_button.text = "شروع مسابقه"
	start_button.visible = true
	_set_play_controls(false)

func _start_or_resume() -> void:
	if not crashed and not running and start_button.text == "ادامه مسابقه":
		running = true
		message_label.text = ""
		start_button.visible = false
		_set_play_controls(true)
	else:
		_start()

func _start() -> void:
	for car in traffic:
		car.queue_free()
	traffic.clear()
	lane = 1
	target_x = 0
	bike.position = Vector3(0, 0.15, 2)
	bike.rotation = Vector3.ZERO
	speed = 12
	boost_left = 0
	distance = 0
	score = 0
	coins = 0
	elapsed = 0
	spawn_timer = 0.8
	crashed = false
	running = true
	message_label.text = ""
	start_button.visible = false
	_set_play_controls(true)

func _left() -> void:
	if running:
		lane = max(0, lane - 1)
		target_x = LANES[lane]

func _right() -> void:
	if running:
		lane = min(2, lane + 1)
		target_x = LANES[lane]

func _boost() -> void:
	if running:
		boost_left = 1.8

func _pause() -> void:
	if running:
		running = false
		message_label.text = "بازی متوقف شد"
		start_button.text = "ادامه مسابقه"
		start_button.visible = true
		_set_play_controls(false)
	elif not crashed and start_button.visible:
		running = true
		message_label.text = ""
		start_button.visible = false
		_set_play_controls(true)

func _spawn_car() -> void:
	var car := Node3D.new()
	var lane_id := rng.randi_range(0, 2)
	car.position = Vector3(LANES[lane_id], 0, -95)
	add_child(car)
	var colors := [Color(0.82, 0.13, 0.08), Color(0.12, 0.42, 0.78), Color(0.86, 0.68, 0.12), Color(0.75, 0.78, 0.82), Color(0.12, 0.55, 0.3)]
	var body_color: Color = colors[rng.randi_range(0, colors.size() - 1)]
	_box(car, Vector3(1.75, 0.75, 3.2), Vector3(0, 0.85, 0), body_color)
	_box(car, Vector3(1.42, 0.55, 1.45), Vector3(0, 1.48, -0.15), Color(0.12, 0.2, 0.27))
	_box(car, Vector3(1.12, 0.38, 0.08), Vector3(0, 1.5, 0.63), Color(0.28, 0.48, 0.58))
	for x in [-0.62, 0.62]:
		_box(car, Vector3(0.22, 0.14, 0.08), Vector3(x, 1.02, 1.62), Color(1.0, 0.88, 0.55))
		_box(car, Vector3(0.22, 0.13, 0.08), Vector3(x, 0.95, -1.62), Color(0.9, 0.035, 0.025))
		for z in [-1.0, 1.0]:
			_cylinder(car, 0.32, 0.2, Vector3(x, 0.42, z), Color(0.025, 0.025, 0.03), PI / 2)
	traffic.append(car)

func _process(delta: float) -> void:
	var dt: float = minf(delta, 0.04)
	_update_engine_audio(dt)
	if not running:
		return
	elapsed += dt
	var boosting := boost_left > 0
	boost_left = max(0.0, boost_left - dt)
	speed = move_toward(speed, 20.0 if boosting else 12.0 + min(elapsed * 0.12, 5.0), dt * 4.0)
	distance += speed * dt
	score = int(distance * 1.6) + coins * 25
	bike.position.x = lerp(bike.position.x, target_x, min(1.0, dt * 8.5))
	var wanted_lean: float = clampf((target_x - bike.position.x) * -0.15, -0.34, 0.34)
	lean = lerp(lean, wanted_lean, dt * 6.0)
	bike.rotation.z = lean
	bike.position.y = 0.15 + (0.045 if boosting else 0.0) + sin(elapsed * 13.0) * 0.018
	_update_orbit_camera()
	for seg in road_segments:
		seg.position.z += speed * dt
		if seg.position.z > 30:
			seg.position.z -= ROAD_LENGTH
	for tree in scenery:
		tree.position.z += speed * dt
		if tree.position.z > 18:
			tree.position.z = -rng.randf_range(135, 190)
			tree.position.x = rng.randf_range(-24, -10) if tree.position.x < 0 else rng.randf_range(10, 24)
	spawn_timer -= dt
	if spawn_timer <= 0:
		_spawn_car()
		spawn_timer = rng.randf_range(1.05, 1.75) * (1.0 if elapsed < 30 else 0.78)
	for car in traffic.duplicate():
		car.position.z += speed * dt
		if abs(car.position.z - bike.position.z) < 2.15 and abs(car.position.x - bike.position.x) < 1.65:
			_crash()
			return
		if car.position.z > 16:
			traffic.erase(car)
			car.queue_free()
			coins += 1
			_update_hud()
	_update_hud()

func _update_hud() -> void:
	score_label.text = "امتیاز  %06d" % score
	coin_label.text = "سکه  %d" % coins
	speed_label.text = "سرعت  %d km/h" % int(speed * 3.6)

func _crash() -> void:
	crash_sound_left = 0.28
	running = false
	crashed = true
	best = max(best, score)
	message_label.text = "تصادف کردی!\nامتیاز: %d" % score
	start_button.text = "مسابقه دوباره"
	start_button.visible = true
	_set_play_controls(false)

func _update_orbit_camera() -> void:
	if camera == null or bike == null:
		return
	var radius := 8.5
	var horizontal := cos(camera_pitch) * radius
	var offset := Vector3(sin(camera_yaw) * horizontal, sin(camera_pitch) * radius + 1.1, cos(camera_yaw) * horizontal)
	camera.global_position = bike.global_position + offset
	camera.look_at(bike.global_position + Vector3(0, 0.9, 0), Vector3.UP)

func _unhandled_input(event: InputEvent) -> void:
	var viewport_size := get_viewport().get_visible_rect().size
	if event is InputEventScreenTouch:
		var touch := event as InputEventScreenTouch
		if touch.pressed:
			camera_dragging = touch.position.y < viewport_size.y - 150.0 and not (touch.position.x > viewport_size.x - 125.0 and touch.position.y < 105.0)
		else:
			camera_dragging = false
	elif event is InputEventScreenDrag and camera_dragging:
		var drag := event as InputEventScreenDrag
		camera_yaw -= drag.relative.x * 0.008
		camera_pitch = clampf(camera_pitch + drag.relative.y * 0.006, -0.18, 1.05)
		_update_orbit_camera()
	elif event is InputEventMouseButton and event.button_index == MOUSE_BUTTON_LEFT:
		if event.pressed:
			camera_dragging = event.position.y < viewport_size.y - 150.0 and not (event.position.x > viewport_size.x - 125.0 and event.position.y < 105.0)
		else:
			camera_dragging = false
	elif event is InputEventMouseMotion and camera_dragging and Input.is_mouse_button_pressed(MOUSE_BUTTON_LEFT):
		camera_yaw -= event.relative.x * 0.008
		camera_pitch = clampf(camera_pitch + event.relative.y * 0.006, -0.18, 1.05)
		_update_orbit_camera()

	if not running:
		return
	if event.is_action_pressed("ui_left"):
		_left()
	elif event.is_action_pressed("ui_right"):
		_right()
	elif event.is_action_pressed("ui_accept"):
		_boost()
