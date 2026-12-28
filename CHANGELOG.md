# Changelog

All notable changes to MDI 3D (the JOGL-based 3D add-on for the MDI
scientific visualization framework) are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/).

No changelog was kept during development prior to this file, so the entry
below has been reconstructed from the commit history since the `v1.0.0c`
tag — effectively the whole feature-development arc of this project to date.

## [Unreleased]

## [1.0.6] - 2026-12-28

### Added

- `IsoSurface` finds the surface on which a quantity known on a grid has a given
  value, as a mesh of triangles with smooth normals and a color at each vertex.
- `Surface3D` draws such a mesh as a smooth, lit surface. The mesh can change
  every frame, and a plane can cut the surface open to show what is inside.

### Changed

- Updated the base-framework dependency to MDI 1.4.1, in which 2D plots can find
  a clear place for the legend and extra text by themselves.

## [1.0.5] - 2026-12-25

### Changed

- Updated the base-framework dependency to MDI 1.3.0, which adds "Save Image…"
  to the popup menu of 2D views and fixes the shared information dialog showing
  another view's page.

### Fixed

- Creating the first `Panel3D` on the event dispatch thread can no longer
  freeze a macOS application. JOGL's startup waits for the system's main
  thread, which may itself be waiting for Swing (for example to answer an
  accessibility query). `Panel3D` now starts JOGL on another thread and keeps
  handling events meanwhile, as a modal dialog does. Applications no longer
  need to call `GLProfile.initSingleton()` in the background first, though
  doing so still works.

## [1.0.4] - 2026-12-07

### Fixed

- Removing items with `Panel3D.removeItem()` or `clearItems()` now releases
  their OpenGL resources on the GL thread. Previously only closing the whole
  panel did, so the geometry-slice demo leaked three axis text renderers on
  every slider move.
- A mouse-drag or X/Y/Z/1/2/4 key rotation no longer renders the frame twice.
- `Sphere`, `Cylinder` and `PointSet3D` now keep their color in the standard
  `FILLCOLOR`/`FILLALPHA` properties, so a translucent color actually draws
  translucent (in the transparent pass) and `setFillColor`/`setFillAlpha`
  (including `AlphaSlider`) take effect on them.
- Lit items keep their color's alpha; the material alpha was fixed at 1.0.
- `Axis3D` no longer throws a `NullPointerException` when built with fewer
  than two ticks.
- `AizawaModel` publishes each step as one immutable `AizawaSnapshot`, so the
  trail and the head marker always come from the same step.
- Arcball rotation normalizes the mouse by the panel's logical size, so on
  HiDPI (Retina) displays the rotation center is the panel's center.
- `ScatterPlot3D.clear()` called off the EDT can no longer wipe out points
  added right after it; delayed repaints use one Swing timer instead of a new
  thread each time.
- Box outlines: the lit cube now draws all 12 edges (it was missing the four
  vertical ones), and the unlit cube honors its `lineWidth`.
- `Panel3D`: the transparency sort applies rotation before scale, as the
  render does; an item that throws while drawing can no longer leave depth
  writes off; removed an invalid `glEnable(GL_COLOR)` and dead queries.
- `Sphere` gridlines are no longer mostly hidden by the surface: the fill is
  pushed back with polygon offset and the lines are lifted just enough that
  their straight segments stay above it (most visible on the globe demo).

### Changed

- `Axis3D` draws its title and tick labels with `TextRendering3D` in a single
  text pass, instead of its own `TextRenderer` with one pass per label.

### Documentation

- `Panel3D.reinitGLContext()` and `refreshQueued()` Javadoc now say what they
  do (a repaint, and nothing); `Line3D.lineItemTest` is deprecated.
- README and the kinetics demo's info text now describe the model as it is:
  an ideal gas of non-interacting particles bouncing off the walls, publishing
  an immutable snapshot copy each step. README Maven coordinates updated to
  1.0.3 / MDI 1.2.4.

## [1.0.3] - 2026-11-18

### Fixed

- `KineticsModel` publishes an independent, stable snapshot after every
  update instead of handing the display a reference to its working front
  buffer (correction from technical review).

### Changed

- Updated the base-framework dependency to MDI 1.2.4.
- Removed the unused `jackson-databind` dependency.
- The build uses `maven.compiler.release` 17.

## [1.0.2] - 2026-09-15

### Added

- `AlphaSlider` (`adapter3D`): a small labeled 0-255 slider for a
  "volume alpha" control on a `Panel3D`-based view, with an optional
  `IntConsumer` callback so a caller can propagate the new value to its
  own items' `FILLALPHA` before the resulting `refresh()` repaints.
  Generalized out of a CED-specific (`mdi_ced`) copy of the same widget.

### Changed

- Updated the base-framework dependency to MDI 1.2.3, making MDI-3D 1.0.2
  and MDI 1.2.3 the tested release pair used by the reference book.

## [1.0.1] - 2026-08-31

### Added

- Phong lighting for the built-in 3D primitives (Sphere, Cube, Cylinder,
  Quad3D).
- A rotating MDI-logo demo view, with independently-tilted, precessing
  spin-axis panes.
- A 3D scatter plot demo view.
- An Aizawa strange-attractor demo view.
- A 2D drawing view added alongside the 3D demos, to demonstrate 2D and 3D
  views coexisting in the same MDI application.
- `AbstractViewInfo` added for the remaining five 3D demo views, for
  consistent "about this view" info dialogs.
- A Save/Copy Image menu for 3D views, built on the new
  `BaseView.getImageComponent()` hook — added to MDI itself (1.2.2)
  specifically to unblock this feature.
- Graceful fallback when OpenGL is unavailable, instead of failing outright.
- Opted into `BaseMDIApplication.exitOnClose()`, so the native window close
  button behaves the same as Quit.

### Changed

- `createInitialItems()` is now deferred to the first GL `init()` call
  rather than running in the constructor.
- Keyboard handling consolidated into one source of truth.
- Removed the unused `basic/` package.
- README and LICENSE brought up to date, including the switch to the MIT
  license.
- Now depends on the released MDI 1.2.2 (tracking MDI's own releases
  throughout development: 1.0.1 → 1.1.0 → 1.2.1 → 1.2.2).

### Fixed

- `RenderStyle.SPHERES` now actually renders lit spheres.
- A `TextRenderer` OpenGL resource leak.
- Item add/remove atomicity hardened.
- A point-clearing race condition and control-panel clipping issue in the
  scatter-plot demo.
- `KineticsModel.reset()` now properly supports a new count/length.
- A missing explanation-text item in `DrawingDemoView`; the explanation text
  is now centered and configured like an ordinary item.
- Sizing on small/Linux laptop displays.
- A double-initialization bug.
- `Axes3D`'s constructor no longer silently swallows exceptions from
  malformed `limits`/`labels` arrays — a bad call now fails loudly instead of
  leaving behind a broken, childless item with only a stderr stack trace as a
  clue.

### Documentation & Testing

- Complete Javadoc coverage and new unit tests.
- A further audit pass: documented `Panel3D.addItem`'s synchronization
  rationale and the `deltaX`/`deltaY`/`deltaZ` vs. `rotateX`/`Y`/`Z`
  auto-refresh asymmetry; added unit tests for `Support3D`'s triangle
  subdivision math, `GlobeCountryLines3D`'s dateline-splitting and
  lon/lat-to-xyz sphere mapping, and `KineticsModel`'s entropy/
  temperature-scaling behavior.

[Unreleased]: https://github.com/heddle/mdi-3D/compare/v1.0.6...develop
[1.0.6]: https://github.com/heddle/mdi-3D/compare/v1.0.5...v1.0.6
[1.0.5]: https://github.com/heddle/mdi-3D/compare/v1.0.4...v1.0.5
[1.0.4]: https://github.com/heddle/mdi-3D/compare/v1.0.3...v1.0.4
[1.0.3]: https://github.com/heddle/mdi-3D/compare/v1.0.2...v1.0.3
[1.0.2]: https://github.com/heddle/mdi-3D/compare/v1.0.1...v1.0.2
[1.0.1]: https://github.com/heddle/mdi-3D/compare/v1.0.0c...v1.0.1
