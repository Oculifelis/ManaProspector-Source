# Credits

Mana Prospector is by Oculifelis.

GTCEu Modern by the GregTechCEu team (LGPL-3.0) supplies the prospecting map screen, the
scanning modes and the item component system through the installed dependency:
https://github.com/GregTechCEu/GregTech-Modern

The two prospector textures are recolours of GTCEu Modern's 1.4.6 portable scanner texture
(LGPL-3.0). They stay under LGPL-3.0; a copy of the original is in `tools/donor/`, and
`tools/make_textures.py` makes the recolours from it.

Botania by Vazkii and contributors supplies mana, the mana item API and the crafting
materials through the installed dependency: https://github.com/VazkiiMods/Botania
The ingot textures in `tools/donor/` are Botania's and are used only as colour references.

No dependency code is bundled. The MIT license covers this repository's own code; each
dependency and the recoloured textures keep their own licenses.

The Gradle wrapper is from Gradle and licensed under Apache-2.0; its license is
in `licenses/Apache-2.0.txt`.
