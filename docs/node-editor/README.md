# CodeLove Node Editor — user guide

[Português](pt-BR.md) · [Español](es.md)

> Experimental mode. The regular Lua editor remains the primary editor. Test your project on Android before relying on the Node Editor in a game.

## Getting started

Create a project or select its folder. Create a new Lua file using the Node Editor option, preferably `main.lua` in a new project. Enter the visual mode from the header, use **+** to add nodes and tap a node to select it. The parameter tool opens a draft: the check button applies it; X cancels it. Move around the canvas and pinch to zoom.

Triangular ports carry **execution** (which action happens next); circular ports carry **data** (number, text or boolean). Connect an event to actions in order and connect data outputs to matching inputs. A disconnected input uses its editable fallback. The Lua preview is read-only. Save writes the paired Lua and visual metadata; Play does not save. For a Node-owned root main.lua, Play can run the current graph in an isolated snapshot.

Keep the project's hidden `.codelove/` directory when backing it up. Editing a Node-owned Lua file in another app can invalidate its visual nodes; the actual Lua is preserved. Ordinary Lua files remain editable in the regular editor. Node metadata is not included in the normal game export.

## Tutorials

1. **Hello on screen:** connect `love.draw` → Draw text. Set value to Hello, X to 20, Y to 20. Run. The text is drawn each frame.
2. **Touch counter:** in `love.load`, Create variable `score` as number 0. In `love.touchpressed`, Change variable `score` by increasing 1. In `love.draw`, connect Draw text to Read variable `score` (number) through the data port. Save and run; each touch should increase the number.
3. **Image and audio:** place `assets/player.png` and `assets/click.ogg` in the project. In `love.load`, connect Load image (`player`) → Load audio (`click`, Static). In `love.draw`, Draw image named `player` at (100,100). In `love.touchpressed`, set Audio control to Play with name `click`. The form's preview is not the game's playback.
4. **Animation:** for a 128×32 sprite sheet with four 32×32 frames, load it as `sheet` in `love.load` and then Create animation named `walk`, image `sheet`, width/height 32, count 4, FPS 8. Tap the sheet to select frames; the sequence field defines the order, e.g. 2,4,1. Use first frames restores the count mode. In `love.update`, Update animation `walk`; in `love.draw`, Draw animation `walk` at (100,100). Images must be real files in the project.
5. **Physics:** in `love.load`, create a world (X=0,Y=500), a dynamic body `box` centered at (100,50), size 32×32, and a static body `floor` centered at (160,220), size 320×20. In `love.update`, Update physics. In `love.draw`, draw a rectangle with width/height 32 and connect its X/Y to math nodes subtracting 16 from the body's X/Y outputs. Draw the floor at (0,210), width 320, height 20. Adjust the layout for your screen. The collision bodies do not render themselves; this example draws an axis-aligned representation. Use a physics angle output with image/animation drawing when rotation is needed.

## Node reference

**Node titles:** the selected operation appears on the canvas, e.g. Add (+), Subtract (-), Greater than (>) and Equal to (==). The catalog retains the operation families.

### Events

- **`love.load`** — Runs once at game startup; initialize resources and state.
- **`love.update`** — Runs each game update; the numeric `dt` port is the elapsed time in seconds. Connect it to calculations executed within this event, such as speed × dt.
- **`love.draw`** — Runs each rendered frame; draw visible content.
- **`love.keypressed`** — A key was pressed.
- **`love.keyreleased`** — A key was released.
- **`love.mousepressed`** — A pointer button was pressed.
- **`love.mousereleased`** — A pointer button was released.
- **`love.touchpressed`** — A touch began.
- **`love.touchmoved`** — An active touch moved.
- **`love.touchreleased`** — A touch ended.
- **`love.focus`** — Window focus changed.
- **`love.resize`** — The game window changed size.

### Values

- **Text** — Outputs literal text, e.g. Hello.
- **Number** — Outputs a number, e.g. 32 or 0.5.
- **Boolean** — Outputs true or false.

### Variables

- **Create variable** — Create or replace a named number, text, boolean or table; execute this action.
- **Read variable** — Output the current value of a matching name and type.
- **Change variable** — Increase or decrease a number by an amount, or toggle a boolean.

Duplicating a table gives the copy its own name (such as player_2) and independent fields. A table cannot be converted to a scalar or deleted while its fields are referenced. A reference to a known property must use its declared type.

### Mathematics

- **Math operation** — Two numeric inputs A and B. Select +, −, ×, ÷, remainder (%) or power (^); output is a number. Example: 10 + 5 = 15.

**Square root** — Literal numbers must be nonnegative. A negative computed input returns zero.

Division and remainder require a nonzero divisor. Power must have a finite real result. Invalid fixed calculations cannot be applied; invalid dynamic calculations report an explicit runtime error.

### Comparison

- **Comparison** — Compare A and B using equal, different, greater, less, greater/equal or less/equal. Equality supports text, number and boolean variants; ordering requires numbers. Example: 8 > 3 → true.

### Logic

- **AND** — True only when both inputs are true.
- **OR** — True if at least one input is true.
- **NOT** — Invert a boolean.

### Control flow

- **If** — Run the True branch if the condition is true, then After.
- **If / Else** — Run exactly one of the True/False branches, then After.
- **For** — Repeat its body a numeric number of times, then After. No loop-index output; keep counts reasonable.

### Lua integration

- **Read external number** — Read a numeric global or module field, e.g. player.health.
- **Set external number** — Assign a numeric value to an existing external reference.
- **Read external text** — Read text from an external reference.
- **Set external text** — Assign text to an external reference.
- **Read external boolean** — Read an external boolean.
- **Set external boolean** — Assign a boolean to an external reference.
- **Load module** — Load a module via require; use a dotted module name without .lua.
- **Call function** — Call an external function without arguments.
- **Call function (1 arg.)** — Call an external function with one data argument; no return-value output.

### Graphics

- **Set color** — Set drawing RGBA, each channel 0–1; affects subsequent drawings.
- **Background color** — Set the game background color (RGBA).
- **Draw rectangle** — Draw a filled rectangle from top-left X/Y, width and height.
- **Draw circle** — Draw a filled circle from center X/Y and radius.
- **Draw line** — Draw a line from X1/Y1 to X2/Y2.
- **Draw text** — Draw a value as text at X/Y.
- **Screen width** — Output the current screen width.
- **Screen height** — Output the current screen height.

### Images

- **Load image** — Load a named image from a project-relative path; usually in love.load. The form previews Android-supported image files.
- **Draw image** — Draw the named loaded image at X/Y, angle in degrees and uniform scale (1 = original size).

### Audio

- **Load audio** — Load a named sound from the project. Static for short effects, Stream for music; Android preview may support different formats from LÖVE.
- **Audio control** — Select play/resume, pause or stop for a loaded resource.
- **Repeat audio** — Set whether playback repeats.
- **Audio volume** — Set volume from 0 (silent) to 1 (full).

### Tables (lists)

- **Create list** — Create a named empty list.
- **Add item** — Append a number, text or boolean.
- **Replace item** — Replace an existing item by one-based index and type.
- **Read item** — Output an existing item by one-based index and expected type.
- **Remove item** — Remove an item by its index; following items shift.
- **Item count** — Output the number of items.

Positions must be positive integers when entered directly or supplied by a Number node. Computed positions round down (1.9 selects item 1); positions outside the list still produce an error.

### Physics

- **Create physics world** — Create the single physics world with X/Y gravity. Positive Y points down.
- **Update physics** — Advance the world; connect once to love.update.
- **Create rectangular body** — Create a named rectangle at center X/Y, width and height, dynamic or static. It is not drawn automatically.
- **Set velocity** — Set the named body's horizontal and vertical velocity.
- **Apply impulse** — Apply a one-time impulse in X/Y to a dynamic body.
- **Body X** — Output the body's center X.
- **Body Y** — Output the body's center Y.
- **Body angle (degrees)** — Output the body rotation in degrees.
- **Check contact** — Output whether two named bodies are currently touching. Not a collision-event callback.

### Animations

- **Create animation** — Build an animation from a named image, frame width/height, count or ordered frame selection and FPS. The grid starts at the top left.
- **Update animation** — Advance the named animation; connect once to love.update.
- **Draw animation** — Draw the current frame at X/Y, angle in degrees and scale.

### Debugging

- **Print to console** (`print`) — Print a value to the runtime console, not the screen. Use for debugging.

## Important limits

- Only `love.update` exposes its callback argument (`dt`) as a data port. Other callback arguments appear in generated Lua but do not yet have visual outputs. Using `dt` in another event blocks preview, save and play; store a calculated value in a variable to use it elsewhere. Input-specific conditions, loop index output and arbitrary Lua-to-node conversion are not available.
- Named variables and lists exist in the generated Lua file during a game session, not as permanent storage. Variable names and types must match. Unset local variables default to 0, empty text or false. Lists are one-based.
- Lua integration requires existing references. Use dotted globals such as `player.health` or module fields such as `modules.player:stats.health`. Function calls have zero or one argument, no return port or implicit self.
- Physics supports one world and rectangular bodies only; previews illustrate literal parameters rather than run Box2D. Contact polling can miss brief collisions. Animations use equal-size grid frames, repeat in a loop, and have no irregular atlas, timeline or frame events. A custom sequence is limited to 1024 characters, with unique positive frame indices. Large images may be reduced for preview; actual game assets remain unchanged.
- Android image/audio preview support is not identical to LÖVE. Missing, unsupported, ambiguous or runtime-dependent resources may have no preview. Test the actual game and export before release.
