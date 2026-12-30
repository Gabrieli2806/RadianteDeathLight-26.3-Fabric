# Radiante Death Light

![Two skeletons in the morning: the one in the sun burns, and the one in the shadow of a wall does not](docs/images/burn.webp)

An addon for [Radiante](https://github.com/Gabrieli2806/Radiante), the ray tracing mod for Minecraft Java: undead burn only
where the sun's light really reaches them.

## Requirements

| | |
|---|---|
| Minecraft | 26.4 (branch `mc/26.4`), 26.3 (`main`) or 26.2 (`mc/26.2`) |
| Loader | Fabric, with Fabric API |
| Radiante | A version with its **Addons** settings: 1.2.0 or newer |

It works in singleplayer, as Radiante is a client mod.

## How it works

Minecraft burns a zombie or a skeleton when there is open sky right above it, wherever the sun is. This mod asks Radiante where
the sun it draws is, and traces rays towards it from the mob's head, waist and feet. If one gets through, the mob burns; a wall,
a tree or a hill in the way protects it. Glass and ice let the light through.

Undead also look for that real shade: they walk to the nearest spot the sun does not reach and keep their paths out of the sun.

![The same skeletons with their rays drawn: three yellow ones up to the sun, and red ones that end at the wall](docs/images/rays.webp)

*The rays drawn by `/deathlight rays`: yellow reaches the sun, red is stopped by something.*

## Commands

| Command | Permission | What it does |
|---|---|---|
| `/deathlight rays` | Everyone | Shows or hides the rays of the undead near you |
| `/deathlight status` | Game masters (level 2) | Says where the sun is and, for each undead within 32 blocks, whether it is lit, what shades it and whether it is burning |

## Configuration

The options are in Radiante's own settings (`F6`), under **Addons**, and are kept in
`radiante/addons/radiantedeathlight.properties`.

![Radiante's settings with the Addons section open: Death Light and its four options](docs/images/settings.webp)

| Option | Default | What it does |
|---|---|---|
| Burn in Traced Sunlight | On | Undead burn only where the sun's rays reach them. Off: Minecraft's open-sky test |
| Hide in Real Shade | On | Burning undead walk to a spot the rays do not reach. Off: any block over their head |
| Zombies Seek Shade | On | Zombies, zombie villagers and drowned hide from the sun like skeletons |
| Show Sun Rays | Off | The same as `/deathlight rays` |

## For mod developers

It is a small, complete example of Radiante's API: `Sunlight.java` asks where the sun is and `DeathLightSettings.java` adds the
options. The [API guide](https://github.com/Gabrieli2806/Radiante/blob/mc/26.4/docs/en/api.md) explains both.

## Support

[Discord](https://discord.gg/DhBbAzugZ9)
