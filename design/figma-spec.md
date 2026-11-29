# Spanda: Figma specification (M0 fallback)

"Spanda" is a working name. This file, `tokens.json` and `characters/` are enough to
build the Figma file by hand, or to build the UI without Figma.

## 0. Status

| Part | State |
|---|---|
| Page 1 System (tokens, icons, components) | Specified |
| Page 2 Characters (Panda, Spider, states, skins) | SVG delivered |
| Page 3 Screens | **PARTIAL**: section 11 (screen list) was not received. Only screens named in the received text are specified, all marked *provisional* |

## 1. File setup (free Starter plan)

Design to the limit given in the brief: **3 pages, no variable modes**. The official Figma
pages checked on 2026-11-29 did not state the page or mode numbers clearly, so confirm
them inside your own file. This layout works either way.

- Pages: `1 System`, `2 Characters`, `3 Screens`.
- Variable collections: `Light`, `Dark`, `AMOLED`. Each has the same role names, taken
  from `tokens.json > color.schemes`.
- One collection `Brand` (`color.brand`) and one `Scale` (spacing, radius, size).
- Spider accent: styles `Spider/Light`, `Spider/Dark`, `Spider/AMOLED`, containing only
  the roles in `color.characterOverrides.spider`.
- Android 12+ dynamic color replaces the scheme at runtime. Character artwork never
  changes with it. Figma shows the fixed brand schemes only.

## 2. Colour (Material 3 roles)

`tokens.json` role names are the Material 3 `ColorScheme` names.

| Brand colour | Light-theme use |
|---|---|
| Bamboo Green `#5DBB63` | `primaryContainer`. It is too light for white text, so `primary` is the darker `#2B6E35` |
| Forest `#1F3D2B` | `secondary` |
| Cream `#FFF8EC` | `background`, `surface` |
| Panda Black `#1B1B1F` | `onSurface` |
| Blush `#FFB5C2` | `secondaryContainer` |
| Sky `#7CC6FE` | `tertiaryContainer` |
| Web Violet / Neon Cyan / Midnight | Spider overrides. Dark Spider surface is Midnight; AMOLED stays `#000000` |

`python3 design/tools/check_design.py` verifies text pairs at 4.5:1 or better and
`outline` at 3:1 or better, in all six scheme combinations.

## 3. Type, spacing, shape, elevation

- Text styles: the 15 names in `tokens.json > typography.scale`.
- **Hindi and Nepali:** Fredoka and Inter have no Devanagari subset
  ([Inter metadata](https://raw.githubusercontent.com/google/fonts/main/ofl/inter/METADATA.pb),
  [Fredoka metadata](https://raw.githubusercontent.com/google/fonts/main/ofl/fredoka/METADATA.pb)).
  The app will rely on Android's system fallback font for Devanagari. In Figma, use
  Noto Sans Devanagari for those strings. Line heights are generous so vowel marks have
  room; this still needs checking on the phone.
- Both fonts are OFL-1.1. They will be bundled in the APK and make no network calls.
- Spacing, radius and elevation: use the token names (`space/lg`, `radius/md`, ...).
  Elevation shadows: black, y = value, blur = 2 x value, 18 % opacity. Level 0 has none.
  In dark and AMOLED themes, show height with the `surfaceContainer*` colours.

## 4. Icons

Material Symbols **Rounded** (Apache-2.0), weight 500, 24 dp. Starting set: `mic`,
`mic_off`, `stop_circle`, `bedtime`, `visibility_off`, `settings`, `keyboard`, `send`,
`check_circle`, `error`, `warning`, `cloud_off`, `cloud_upload`, `lan`, `shield`,
`accessibility_new`, `notifications`, `layers`, `home`, `chat`, `pets`, `deployed_code`.

## 5. Components

Every component uses Auto Layout. Touch targets are at least 48 x 48.
Variant properties are written `Property=values`.

| Component | Size and layout | Variants |
|---|---|---|
| Button | h 48, pad-x 24, gap 8, radius full, `labelLarge` | `Style=filled,tonal,outlined,text,danger`; `State=enabled,pressed,disabled,loading`; `Icon=none,leading` |
| Chip | h 32 (48 touch), pad-x 12, radius sm | `Type=assist,filter,suggestion`; `Selected=false,true`; `State=enabled,disabled` |
| Feature card | min h 112, pad 16, gap 8, radius lg; icon 32, title, one-line text, requirement badge | `Requires=offline,lan,internet`; `State=ready,needs-permission,unavailable,limited` |
| Switch | Material 3, 52 x 32 | `On=false,true`; `State=enabled,disabled` |
| Slider | track h 16, thumb 4 x 44, value label | `State=enabled,pressed,disabled`; `Steps=continuous,discrete` |
| List item | min h 56, pad-x 16, gap 16 | `Lines=1,2,3`; `Leading=none,icon,avatar`; `Trailing=none,chevron,switch,text` |
| Bottom sheet | top radius xl, handle 32 x 4, pad 24 | `Height=peek,half,full` |
| Voice waveform | h 48, 24 bars, w 4, gap 3, radius full | `State=idle,listening,thinking,speaking,muted`; bar height follows mic level |
| Speech bubble | max w 280, pad 12/16, radius lg, 12 tail, up to 3 chips | `Tail=left,right`; `Content=caption,partial,answer,chips`; empty bubble is hidden and click-through |
| Action-timeline pill | h 40, radius full, step dot + `labelMedium`, stop button | `Status=running,waiting-confirm,done,failed,stopped` |
| Permission-step card | pad 16, radius lg; step number, name, why, what it reads, button | `Status=todo,granted,denied,blocked-restricted` |
| Toast | min h 48, pad-x 16, radius md, `inverseSurface` | `Type=info,success,warning,error`; `Action=false,true` |
| Chat rich card | max w 320, pad 16, radius lg, title, body, source line, actions | `Type=text,weather,wiki,list,reminder,confirm` |
| Data-sending banner | h 32, `tertiaryContainer`, `cloud_upload` + "Sending to <destination>" | `Destination=internet,lan` |

The data-sending banner comes from hard rule 3 (show when data leaves, and to whom).
`danger` buttons and the `confirm` card are visual only; **when** to ask for
confirmation is defined in section 13, which was not received.

## 6. Characters (page 2)

### Import
Drag the SVG files into Figma. Layer ids become layer names. Every file shares one
96 x 96 frame, so layers from different files line up at the same position.

```
characters/<panda|spider>/
  states/<state>.svg     full character in the default skin
  skins/<skin>.svg       idle pose in each of the 4 skins
  variants/*.svg         mouth and eyelid shapes alone ("open" eyelids = no layer)
  effects/<name>.svg     props and effects alone
  rig.json               z-order, pivot points, pose parameters per state
```

Make one component set per character with `State` and `Skin` properties. Skin and state
combine at runtime, so only `states x default skin` and `skins x idle` are exported.

### Layers
- Panda: `body`, `arm_left/right`, `ear_left/right`, `head`, `eye_patch_left/right`,
  `eye_left/right`, `pupil_left/right`, `eyelid_left/right`, `nose`, `mouth`,
  `accessories`.
- Spider: `thread`, `web`, `leg_1..8_upper`, `leg_1..8_lower` (1-4 left, front first;
  5-8 right), `body`, `head`, `eye_left/right`, `pupil_left/right`,
  `eyelid_left/right`, `mouth`, `accessories`.
- State props are separate `effect_<name>` layers. Empty layers are left out of a file.
- Limbs that cross the face move above it in the layer order.

### States
`idle` (+ `blink`, `look`, `yawn`; Panda `munch`; Spider `dangle`, `spin_web`),
`listening`, `thinking`, `speaking`, `working`, `happy`, `confused`, `sad`, `sleeping`,
`waking` (one eye open), `back_online`, `dancing`, `driving`, `cold`, `hot`, `charging`,
`birthday`, `wave`, `peek`, `sneak_away`, `giggle`, `hug`, `dizzy`, `angry`, `feeding`.

The static files are key poses. Movement (breathing, backflip, leg tapping, ring pulse,
floating Zzz, ear twitch) is added in code and is not proven by these files. The ninja,
astronaut, frost and festival outfits are the `Skin` property; date-based festival
outfits select the `festival` skin.

### Originality
Both are drawn from basic shapes for this project. No red/blue suit, chest web logo,
mask eyes, martial-arts trousers or belt, or any existing mascot's features. The web is
only a prop that appears while the Spider spins one.

## 7. SVG to Compose pipeline

The converter is written together with the first Compose renderer. It does not exist yet.

1. `build_characters.py` is the source of truth. It writes only `<g>` and `<path>`,
   absolute `M L C Z`, flat colours and baked transforms. The checker enforces this.
2. A Gradle task runs before compilation, reads the SVG folders and `rig.json`, and
   generates Kotlin: for each layer, a list of
   `PathSpec(d, fill, stroke, strokeWidth, opacity)`.
3. Each `d` string is parsed once with
   `PathParser().parsePathString(d).toPath()` and cached.
4. The renderer draws layers in `rig.json` order inside one `Canvas`, scaled by
   `size / 96`. Each part is animated with `withTransform` around its pivot, reading
   animation values in the draw phase, so frames do not recompose the tree.
5. Whole-character dimming (`<g id="character">`) becomes a single layer alpha.
6. If you edit art in Figma, export SVG with "Include id attribute" on. Figma may write
   other elements or transforms, so run the checker; failing files must be simplified.

## 8. Screens (page 3): PROVISIONAL

Frames: phone `393 x 873` (starting guess for the Redmi 12; the real dp size depends on
your display-size setting), tablet `800 x 1280`, foldable unfolded `673 x 841`.
Constraints: top bars pin top, navigation pins bottom, content stretches left-right.
16 side padding, 24 between sections. Draw each in Light and Dark; Home also in AMOLED.

| Screen | Layout, top to bottom | States |
|---|---|---|
| Home | status chips (online, brain layer), character stage 240, speech bubble, waveform, mic button 72, typed input, feature cards in 2 columns | idle, listening, thinking, speaking, offline-sleeping |
| Chat | message list, rich cards, input bar with mic | empty, streaming, unavailable offline |
| Permission setup | progress, permission-step cards, "Skip for now" | per card status |
| Accessibility disclosure | shield icon, "What it can read", "What it does", "What it never stores", "Not now" and "Continue" with equal prominence | shown before system settings |
| Companion | large character, feed button, touch-play area, skins grid, name field | idle, feeding, reaction |
| Character settings | character picker, size slider 40-140 (default 72), opacity, skin, voice, wake phrase, personality, sounds, fade and fullscreen toggles | |
| 3D Stage | full-screen stage, back button, status chip | loading, ready, unavailable |
| Overlay | character 72, bubble to the inner side, quick menu: mute, sleep, hide, stop, settings | idle, faded, listening, working, sleeping |

Tablet Home: two panes (character and voice left, cards right in 3 columns).
Foldable Home: two equal panes split at the fold, nothing interactive on the hinge.

Prototype links: Home → Chat; Home → Companion → Character settings;
Home → 3D Stage; Home → Permission setup → Accessibility disclosure;
Overlay long press → quick menu → settings.

Draft disclosure text (review when section 13 is available):
> **Before you turn on Accessibility.** This lets Spanda read the text and buttons on
> your screen and tap, scroll and type for you when you ask. It does not save screen
> content, passwords, OTPs or card numbers. If you switch on an online feature, the app
> shows what is being sent and to whom. You can turn this off in Android Settings at any
> time.

This text states intended behaviour. It must be re-checked against the code before the
Accessibility feature ships.
