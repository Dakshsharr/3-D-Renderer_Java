Software 3D Renderer

A 3D software renderer written in Java using only the standard library (Swing is used just to show the window). Every 3D step, from the matrix math to the triangle rasterizer, is implemented by hand on the CPU. It loads Wavefront OBJ models and renders them in solid or wireframe mode with an orbit camera, in a resizable window with borderless fullscreen.

Demo

TODO: Add a demo GIF at `docs/demo.gif`.

Quick start

Requires a JDK, version 11 or newer.

sh
git clone https://github.com/Dakshsharr/3-D-Renderer_Java.git
cd 3-D-Renderer_Java
mvn test
java -cp target/classes app.Main

No Maven? Use the plain javac commands in Build and run.

Features
CPU-side triangle rendering with flat Lambert lighting.
Solid and wireframe render modes.
OBJ model loading with validation and line-numbered error messages; open files from the File menu or by drag-and-drop.
Orbit camera (drag to orbit, wheel to zoom), model spin, and an FPS / render-time HUD.
Resizable window: the image is rendered at the window's pixel size and the camera aspect ratio follows it.
Borderless fullscreen (F11).
Built-in cube fallback if the startup model cannot be loaded.
Requirements
Java 11 or newer (a JDK is required to compile). Developed on Java 21.
Maven is optional if you use the plain javac commands below.
Build and run

Run all commands from the repository root. The default model is models/teapot.obj; pass a different OBJ path as the first argument to open another model.

Plain javac

Windows Command Prompt:

bat
if not exist out mkdir out
javac -d out src\app\*.java src\math\*.java src\renderer\*.java src\scene\*.java
java -cp out app.Main models\teapot.obj

Linux / macOS:

sh
mkdir -p out
javac -d out src/app/*.java src/math/*.java src/renderer/*.java src/scene/*.java
java -cp out app.Main models/teapot.obj
Maven

Run the test suite:

sh
mvn test

Compile and run (the project has no runtime dependencies):

sh
mvn package
java -cp target/classes app.Main models/teapot.obj
Controls
Input	Action
Drag with the mouse	Orbit the camera
Mouse wheel	Zoom in or out
W	Toggle wireframe / solid mode
Space	Toggle model spinning
R	Reset the camera view
F11	Toggle borderless fullscreen
Esc	Leave fullscreen
Ctrl+O (Cmd+O on macOS)	Open an OBJ file
Drag and drop a .obj file onto the window	Open that model
Supported OBJ features
Status	Features
Supported	Vertex positions (v); faces using v, v/vt, v//vn, or v/vt/vn; negative indices; convex polygons (triangulated as a fan).
Ignored	Texture coordinates (vt), normals (vn), materials (usemtl, mtllib), and group / object / smoothing records (g, o, s).
Not supported correctly	Concave polygons: fan triangulation does not handle them.

Malformed files (faces with fewer than three corners, bad numbers, out-of-range indices) are rejected with an error that names the file and line.

How it works
Transform. Vertices go through model, view, and projection matrices using homogeneous coordinates.
Clip. Solid triangles are clipped against the near and far planes before the perspective divide, and the framebuffer bounds handle the screen edges. Wireframe edges are clipped against all six frustum planes.
Rasterize. Solid triangles are filled with barycentric edge weights, sampling at pixel centres with sub-pixel precision.
Depth test. A 1/z depth buffer keeps the nearest fragment per pixel (larger value = nearer).
Cull. Backface culling skips triangles that face away from the camera.
Shade. Flat Lambert shading computes one diffuse value per triangle and applies it to the triangle's base colour.

Packages:

math: 3D/4D vectors and 4×4 matrix operations.
scene: camera, light, mesh data, and OBJ parsing.
renderer: framebuffer, render modes, triangle and line rasterization, and shading.
app: Swing window, input controls, model opening, fullscreen handling, HUD, and the render loop.
Performance

On the author's machine at 800×600, the largest model in models/ (49,844 triangles) takes about 18.5 ms per frame in solid mode and about 8.4 ms in wireframe.

CPU: 11th Gen Intel(R) Core(TM) i7-11370H @ 3.30GHz

Larger resolutions, such as fullscreen, take roughly proportionally longer because rendering time grows with the number of pixels.

Project structure
text
src/app/       Swing application, controls, and render loop
src/math/      Vector and matrix math
src/renderer/  Framebuffer, rasterizer, and shading
src/scene/     Camera, mesh, lighting, and OBJ loader
test/          Headless JUnit tests
models/        OBJ models and their credits
docs/          Demo GIF
pom.xml        Maven build and test configuration
Design decisions
Coordinates. Left-handed view space with the camera looking along +Z. OBJ loading flips Z by default to convert from the file's convention, and triangle winding is handled to match.
Depth. The depth buffer stores 1/z, because under perspective projection that value is linear across a triangle on screen and can be interpolated directly.
Fullscreen. Borderless: the window is undecorated and resized to the monitor bounds, then its previous bounds and decorations are restored on exit.
Threads. The render loop and its back buffer belong to the main thread. Swing components and input belong to Swing's event-dispatch thread. Finished frames are copied into a lock-protected front buffer, so painting never sees a half-drawn frame.
Resizing. Only the render thread creates new buffers when the window size changes, so no locking is needed around them.
Known limitations
Flat shading only; there is no per-vertex or per-pixel shading.
Textures and OBJ materials are not rendered.
Concave polygons are not triangulated correctly.
Rendering is CPU-based, so large resolutions are slower.
Operating-system display scaling can make the picture look slightly soft on some setups.
Roadmap
Smooth shading with per-vertex normals.
Texture mapping.
Specular highlights.
Antialiasing.
Correct triangulation of concave polygons.
Tests

The JUnit 5 suite runs headless with mvn test. It covers vector and matrix behaviour, immutability, camera validation, OBJ parsing, framebuffer rasterization and depth testing, renderer clipping and awkward buffer sizes, and input controls. Window interaction (menus, dialogs, fullscreen) is not covered by the headless tests.

Credits and license

Models: see models/CREDITS.md. Code license: MIT, see LICENSE.
