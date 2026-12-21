# skin-steal for Minecraft Java

Client-side mod for Minecraft Java 26.2 and 26.3 on Fabric. Install Fabric Loader 0.19.5 or later and Fabric API for your Minecraft version (Fabric Command API v2 3.1.0 or later is required). Place the mod JAR in your profile's `mods` directory and remove any older copies. The server does not need the mod.

Run `/steal <player>` in the in-game chat. Tab completion suggests players known to the client. The mod saves the skin as a PNG in your profile's `saved-skins` directory (for example, `saved-skins/Alex.png`) and reports the player name and file path in chat. Click the underlined path to open the PNG, just like an F2 screenshot. Repeated exports create new files such as `Alex_2.png`.

Players can be outside render distance as long as the client has their profile and can load the skin. Players shown in the Tab list usually meet this requirement. The mod exports the skin selected by the client, including server-provided replacements the client has applied. If the profile has no skin texture and Minecraft shows a default skin, the default skin is exported. If the profile is unavailable or the client cannot apply the supplied texture, the command reports an error. It does not look up skins by username online. Armor, capes, and separate cosmetic effects are excluded.

## Building from source

Install JDK 25 and Gradle 9.9.0 or later. Run `gradle build` to build against Minecraft 26.2 or `gradle build -PminecraftVersion=26.3` to build against Minecraft 26.3. The JAR is written to `build/libs/`.
