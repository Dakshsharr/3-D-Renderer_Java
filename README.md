# Software 3D Renderer

A 3D software renderer written in Java using the standard library for the application, with Swing for the desktop window. The matrix math, clipping, and triangle rasterizer are implemented by hand on the CPU. It renders Wavefront OBJ models in solid or wireframe mode with an orbit camera, a resizable window, and borderless fullscreen.

Models are kept in a **SQLite model library**. Uploading an OBJ file parses it once and stores every vertex and triangle as rows in the database; the renderer then loads models from the database, not from files. The library can be searched, and models can be renamed, recoloured, exported back to OBJ, and deleted. Failed operations are recorded in an error log table.

## Demo

![Demo](docs/demo.gif)

## Quick start

Requires a JDK 11 or newer and Maven. From a terminal:

```sh
git clone https://github.com/Dakshsharr/3-D-Renderer_Java.git
cd 3-D-Renderer_Java
mvn package
java -jar target/3d-renderer.jar
```

`mvn package` runs the tests and builds one runnable jar with the SQLite driver inside. Run it from the repository root: on the first run it creates `renderer.db` and uploads the four models in `models/` into it. After that it opens the most recently opened model. Pass an OBJ path as the first argument to upload and open that file.

## Features

- CPU-side triangle rendering with flat Lambert lighting.
- SQLite model library: upload OBJ files into the database, then open, search, rename, recolour, export and delete them from the Model Library window (`Ctrl+L`).
- Error log stored in the database, viewable from File > Error Log.
- Solid and wireframe render modes.
- OBJ model loading with validation and line-numbered errors; upload files from the File menu, the library window, or by drag-and-drop.
- Orbit camera (drag to orbit, wheel to zoom), model spin, and an FPS/render-time HUD.
- Resizable window: the render buffer follows the window size and the camera aspect ratio follows the buffer.
- Borderless fullscreen with F11.
- Built-in cube fallback if the startup model cannot be loaded.
- If the database cannot be opened, the app still runs and loads OBJ files directly.

## Requirements

- Java 11 or newer (a JDK is required to compile).
- Developed on Java 21.
- Maven downloads the SQLite JDBC driver (`org.xerial:sqlite-jdbc`). To use the plain `javac` commands below instead, download `sqlite-jdbc-3.50.3.0.jar` into a `lib/` folder first.

## Build and run

Run commands from the repository root. The default model is `models/utah_teapot.obj`; pass another OBJ path as the first argument to open a different model.

### Plain `javac`

Windows Command Prompt:

```bat
if not exist out mkdir out
javac -cp lib\sqlite-jdbc-3.50.3.0.jar -d out src\app\*.java src\db\*.java src\math\*.java src\renderer\*.java src\scene\*.java
java -cp "out;lib\sqlite-jdbc-3.50.3.0.jar" app.Main
```

Linux / macOS:

```sh
mkdir -p out
javac -cp lib/sqlite-jdbc-3.50.3.0.jar -d out src/app/*.java src/db/*.java src/math/*.java src/renderer/*.java src/scene/*.java
java -cp "out:lib/sqlite-jdbc-3.50.3.0.jar" app.Main
```

Without the driver on the classpath the app still starts, shows a "Database unavailable" warning, and opens files directly.

### Maven

Run the test suite:

```sh
mvn test
```

Package and run the application (JUnit is test-only; the SQLite driver is the only runtime dependency and is bundled into the jar):

```sh
mvn package
java -jar target/3d-renderer.jar
```

In an IDE (IntelliJ IDEA, Eclipse, VS Code), open the folder as a Maven project and run `app.Main` with the repository root as the working directory.

## Controls

| Input | Action |
| --- | --- |
| Drag with the mouse | Orbit the camera |
| Mouse wheel | Zoom in or out |
| `W` | Toggle wireframe / solid mode |
| `Space` | Toggle model spinning |
| `R` | Reset the camera view |
| `H` | Toggle the controls help overlay |
| `F3` | Toggle the entire HUD |
| `F11` | Toggle borderless fullscreen |
| `Esc` | Leave fullscreen |
| `Ctrl+O` (Cmd+O on macOS) | Upload an OBJ file to the library and open it |
| `Ctrl+L` (Cmd+L on macOS) | Open the Model Library window |
| Drag and drop a `.obj` file onto the window | Upload and open that model |

## Model library (database)

The library is a SQLite database in a single file, `renderer.db`, created next to where the app is run. It is accessed through JDBC with `PreparedStatement`s only; there is no server to install. You can open the file in [DB Browser for SQLite](https://sqlitebrowser.org/) to look at the tables.

### Tables

| Table | Columns | Purpose |
| --- | --- | --- |
| `models` | `id` (PK), `name`, `original_file_name`, `file_hash` (UNIQUE), `vertex_count`, `triangle_count`, `color`, `uploaded_at`, `last_opened_at`, `open_count` | One row per stored model. |
| `model_vertices` | `model_id` (FK), `idx`, `x`, `y`, `z`; PK (`model_id`, `idx`) | Every vertex of every model. |
| `model_triangles` | `model_id` (FK), `idx`, `v0`, `v1`, `v2`; PK (`model_id`, `idx`) | Every triangle, as indices into that model's vertices. |
| `error_log` | `id` (PK), `occurred_at`, `operation` (UPLOAD / OPEN / EXPORT / DELETE), `file_name`, `line_number`, `message` | Failed operations. |

`models` has a one-to-many relationship with `model_vertices` and with `model_triangles`. Both foreign keys use `ON DELETE CASCADE`, so deleting a model removes its geometry. `error_log` has no foreign key because a failed upload never gets a model id.

### How it works

- **Upload:** the file's SHA-256 hash is checked against `models.file_hash`; if the same file is already stored, the stored copy is opened instead of saving a duplicate. Otherwise `ObjLoader` parses the file, and the model row, all vertices and all triangles are inserted with batched `PreparedStatement`s **in one transaction**. If any insert fails, the transaction is rolled back, so a model is never half-saved.
- **Open:** vertices and triangles are read back with `ORDER BY idx` into arrays, a `Mesh` is built, and every triangle gets the model's colour. `open_count` and `last_opened_at` are updated.
- **Export:** writes a valid OBJ file built only from the database rows.
- **Threads:** uploads, opens and exports run on a `SwingWorker` so the window never freezes, and the render loop never touches the database. All database access goes through `ModelLibrary`, whose methods are `synchronized` because the Swing thread and background workers share one connection.
- **Errors:** parse errors (with their line number), missing files and database failures are written to `error_log` and shown in File > Error Log.

Speed: in testing, all four bundled models (89,250 triangles in total) uploaded in about 0.7 s, and the largest one (49,844 triangles) loaded from the database in about 0.2 s.

## Supported OBJ features

| Status | Features |
| --- | --- |
| Supported | Vertex positions (`v`); faces using `v`, `v/vt`, `v//vn`, or `v/vt/vn`; negative indices; convex polygons triangulated as a fan. |
| Ignored | Texture coordinates (`vt`), normals (`vn`), materials (`usemtl`, `mtllib`), and group/object/smoothing records (`g`, `o`, `s`). |
| Not supported correctly | Concave polygons: fan triangulation does not handle them correctly. |

Malformed faces with fewer than three corners, non-numeric values, or out-of-range indices are rejected with an error that names the file and line.

## How it works

- **Transform:** Vertices go through model, view, and projection matrices using homogeneous coordinates.
- **Clip:** Solid triangles are clipped against the near and far planes before the perspective divide; the framebuffer bounds handle the screen edges. Wireframe edges are clipped against all six frustum planes.
- **Rasterize:** Solid triangles use barycentric weights and sample at pixel centres with sub-pixel precision.
- **Depth test:** A `1/z` depth buffer keeps the nearest fragment per pixel; larger values are nearer.
- **Cull:** Backface culling skips triangles that face away from the camera.
- **Shade:** Flat Lambert shading computes one diffuse value per triangle and applies it to the triangle's base colour.

Packages:

- `math`: 3D/4D vectors and 4×4 matrix operations.
- `scene`: Camera, light, mesh data, OBJ parsing and OBJ writing.
- `db`: SQLite connection and schema, repositories for models and the error log, and the `ModelLibrary` service.
- `renderer`: Framebuffer, render modes, triangle and line rasterization, and shading.
- `app`: Swing window, input controls, Model Library and Error Log windows, model actions, fullscreen handling, HUD, and render loop.

## Performance

On the author's machine at 800×600, the largest model in `models/` (49,844 triangles) takes about 18.5 ms per frame in solid mode and about 8.4 ms in wireframe.

CPU: 11th Gen Intel(R) Core(TM) i7-11370H @ 3.30GHz

Larger resolutions, such as fullscreen, take roughly proportionally longer because rendering time grows with the number of pixels.

## Project structure

```text
src/app/       Swing application, controls, library windows, and render loop
src/db/        SQLite database, repositories, and the ModelLibrary service
src/math/      Vector and matrix math
src/renderer/  Framebuffer, rasterizer, and shading
src/scene/     Camera, mesh, lighting, OBJ loader and writer
test/          Headless JUnit tests
models/        OBJ models and their credits
docs/          Demo GIF 
pom.xml        Maven build and test configuration
README.md      Project documentation
LICENSE        MIT license
```

## Design decisions

- **Coordinates:** Left-handed view space, with the camera looking along +Z. OBJ loading flips Z by default to convert from the file's convention, and triangle winding is handled to match.
- **Depth:** The depth buffer stores `1/z`; under perspective projection this is linear across a triangle on screen and can be interpolated directly.
- **Fullscreen:** Borderless. The window is undecorated and resized to the monitor bounds, then its previous bounds and decorations are restored on exit.
- **Threads:** The render loop and its back buffer belong to the main thread. Swing components and input belong to Swing's event-dispatch thread. Completed frames are copied into a lock-protected front buffer so painting does not see a half-drawn frame.
- **Resizing:** Only the render thread creates replacement buffers when the window size changes, so no locking is needed around those buffers.

## Known limitations

- Flat shading only; there is no per-vertex or per-pixel shading.
- Textures and OBJ materials are not rendered.
- Each model has one colour; per-triangle colours are not stored.
- Uploaded models are centred and scaled to fit a 2-unit box, so an exported model has the original shape but this normalized size.
- Concave polygons are not triangulated correctly.
- Rendering is CPU-based, so large resolutions are slower.
- Operating-system display scaling can make the picture look slightly soft on some setups.

## Roadmap

- Smooth shading with per-vertex normals.
- Texture mapping.
- Specular highlights.
- Antialiasing.
- Correct triangulation of concave polygons.

## Tests

The JUnit 5 suite runs headless with `mvn test`. It covers vector and matrix behaviour, immutability, camera validation, OBJ parsing and writing, framebuffer rasterization and depth testing, renderer clipping and awkward buffer sizes, and input controls.

The database tests (`test/db/ModelLibraryTest.java`) use an in-memory SQLite database. They check that an uploaded model loads back identical to the file, that duplicate uploads are rejected, that a failure halfway through saving rolls back the whole model, that deleting a model cascades to its geometry, that foreign keys are enforced, that export round-trips, and that errors are logged with their line numbers.

Window interaction (menus, dialogs, fullscreen) is not covered by the headless tests.

## Credits and license

Models: see [models/CREDITS.md](models/CREDITS.md). Code license: MIT, see [LICENSE](LICENSE).
