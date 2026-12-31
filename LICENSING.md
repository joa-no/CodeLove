# Licensing scope

Original CodeLove editor and tooling contributions are licensed under GNU GPL version 3 only (GPL-3.0-only), see LICENSE.

Original CodeLove contributions to the standalone runtime shipped in exported games, including app/src/embed and runtime portions of shared sources and build inputs incorporated into standalone games, are instead licensed under the zlib license in LICENSE-runtime.txt. This grant applies only to contributions controlled by the CodeLove author. It does not relicense third-party code or remove its applicable terms. GPL-covered editor and exporter tools are not licensed under zlib by this statement.

LÖVE and all third-party components retain their respective licenses and copyright notices. See license.txt, app/src/normal/assets/codelove-licenses.txt and the corresponding upstream sources. The scope of this grant does not impose GPL on independently authored game content merely by using CodeLove to export it. Games must still comply with the licenses of the runtime and any other libraries they distribute.

## Authorship notices

Copyright (c) 2026 joa-no, for original CodeLove contributions only. This notice identifies CodeLove's own contributions and does not claim ownership of third-party material or expand the scope of copyright protection.

New original editor and tooling source files should carry a copyright notice and `SPDX-License-Identifier: GPL-3.0-only`. New original standalone runtime source files should use `SPDX-License-Identifier: Zlib` instead. Preserve upstream notices verbatim in inherited or mixed files; add a separate notice limited to CodeLove's modifications, using this licensing scope rather than a file-wide SPDX identifier when terms differ. Retain any existing third-party attribution in resources and tools. Unmodified upstream files, vendor submodules, generated notices and third-party marks retain their existing attribution. Original documentation and project-owned resources are covered by the applicable scope above; third-party logos, API names, and other third-party material are not claimed as CodeLove property.

These source notices apply to the development environment itself, not to independently authored game code, generated Lua, user project diagrams, or game assets. The standalone runtime grant and dependency obligations remain unchanged.

Menori and its included Lua dependencies, when the experimental 3D Editor is enabled, retain their upstream terms. They are shipped only as editor assets; see `app/src/normal/assets/scene3d/NOTICE.txt` and the vendored source notices. Exported GLB assets contain scene data, not the Menori library.

The shipped dependency inventory, runtime boundaries, source availability and relinking procedures are documented in [dependency inventory and validation](docs/dependency-audit.md). This statement is not a certification of third-party compliance.

See [source identification and rebuild instructions](docs/rebuild-and-relink.md) for the corresponding source and rebuild procedure.
