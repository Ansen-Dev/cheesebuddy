# Cheese Buddy (Fabric, Minecraft 26.2)

## Build the jar on GitHub
1. Make a new repository and upload everything in this folder, including `.github`.
2. Open the Actions tab, choose the "build" run, and wait for it to finish.
3. Download `cheesebuddy-jar` and unzip it. The jar goes in your `mods` folder, with Fabric API.

## Or build locally (needs JDK 25)
Windows: `gradlew.bat build`   Mac/Linux: `./gradlew build`   Output: `build/libs/`

## Settings menu
Install Mod Menu, then open Mods > Cheese Buddy > settings icon.

## Controls
J: next pose (rebind under Controls, Miscellaneous)
/cheese toggle | next | roam | face | bite | reload
/cheese mode | eyes | items | armour | tint | sneak | tricks
/cheese chibi | minisize <0.2-10> | headsize <1-2.2>
/cheese idle | idledelay <5-120> | build [amazon] | parkour | neo | clear | sounds | godzilla | sync
/cheese pose hop|roll|float|barrel|spin|wobble|flip|sleep
/cheese size|distance|side|height|speed|radius <number>

## Seeing each other's buddies
Put the jar from `paper-plugin/` in your Paper server's `plugins` folder and restart. Everyone who wants to see buddies needs the mod. Without the plugin the mod still works, just for you.
