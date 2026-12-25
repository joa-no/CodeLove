# CodeLove changelog

## 1.4.0

### Before updating

- The CodeLove editor now requires Android 10 (API 29) or later. Exported games still support Android 6.0 (API 23) or later, subject to each game's requirements.
- Back up the entire project, including the hidden `.codelove/` folder. It contains the diagrams needed to edit visual scripts.
- Save before deleting files or moving them outside the project in another app. Once CodeLove confirms that a file is gone, it closes its tab and discards unsaved edits.

### Experimental Node Editor

- Use the button beside Play to build Lua logic in landscape mode. Search for nodes, connect events and actions, duplicate nodes and preview the generated Lua.
- Group named properties in a table, preview graphics and animations, and work with audio, physics and external Lua code.
- Edit generated Lua through its diagram. Ordinary Lua files remain editable as text. See the [Node Editor guide](docs/node-editor/README.md) for limitations.

### Editor and projects

- Choose a local project folder in CodeLove and see its path in the explorer. Android's system picker remains available for import and export.
- Move or delete several items together. If unsaved changes block the operation, the other tabs stay open.
- Review unsaved drafts after interruptions. Saving project files remains manual.
- Customize syntax colors independently of the interface, complete variables and table fields, and read localized Lua syntax errors below the code.

### Running and exporting games

- Inspect logs, frame rate, frame time and the active renderer in the floating console.
- Choose OpenGL, Vulkan or Automatic for APK and AAB exports independently of the preview renderer. OpenGL is the export default. Automatic respects the game's renderer configuration and LÖVE defaults.
- Exported Android games now target Android 16 (API 36).

[Earlier releases](https://github.com/joa-no/CodeLove/releases)
