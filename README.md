# Homes

Homes is a server-side Fabric mod for Minecraft 26.3. Install it on the server only; players can use its commands from an unmodified client. Home data, sharing, and teleport permissions are handled and validated by the server.

Press Minecraft's Quick Actions key (G by default) to open the server-provided Homes dialog directly. It includes create, list my homes, list shared homes, and list shares actions. My Homes opens a scrollable dialog with each saved home and clickable `[Teleport]`, `[Share]`, `[Rename]`, and `[Remove]` actions on its row. Share and Rename open text-entry dialogs; Remove asks for confirmation before deleting. Shared Homes opens a separate scrollable dialog with a `[Teleport]` action for each home shared with you. No client-side mod, custom screen, or custom keybind is used.

## Commands

- `/homes` opens the scrollable dialog for homes available to you; `/homes <page>` prints a page in chat.
- `/homes mine` opens your saved homes; `/homes mine <page>` prints a page in chat.
- `/homes shared` opens homes other players shared with you; `/homes shared <page>` prints a page in chat.
- `/homeshares <name> [page]` prints the players with access to an owned home.
- `/sethome <name>` saves or updates the current location. Quote names containing spaces, for example `/sethome "Base Camp"`.
- `/home <name>` teleports to an owned home.
- `/home shared <owner> <name>` teleports to a shared home. Quote a name containing spaces, for example `/home shared Alex "Base Camp"`.
- `/delhome <name>` deletes one of your homes.
- `/renamehome <old-name> <new-name>` renames one of your homes without changing its location or shares.
- `/sharehome <name> <player>` grants a currently online player teleport-only access. For example `/sharehome "Base Camp" Alex`.
- `/unsharehome <name> <player>` revokes access by the stored player name, even if they are offline.

Home names are case-insensitive, limited to 32 Unicode characters, and may contain letters, numbers, spaces, underscores, and hyphens. Players may save any number of homes. Home data and share grants are persisted by UUID in `homes.json` in the active world directory. Shared access persists when either player is offline.

## Build

The project targets Minecraft 26.3, Java 25, Fabric Loader 0.20.1, Fabric API 0.169.0+26.3, Fabric Loom 1.19, and Gradle 9.6.0 or later. Run `gradle build` from the project directory with Gradle 9.6.0+ installed.
