# Ancla Visual Identity And Adaptive Icon (UX-3 & UX-4)

## Chromatic System (WCAG AA Verified)

Defined in `MainActivity.kt` (`anclaLightColorScheme` and `anclaDarkColorScheme`) and `MnemonicColors.kt` (`MnemonicColorPolicy`):

- Botanical teal (`#1F634D` light / `#B8D9C9` dark) identifies primary actions and practice data. Rose (`#81374E` / `#E7A7B7`) and ochre (`#765727` / `#EBC58B`) distinguish supporting information.
- Stone surfaces (`#FCFCF8` / `#141A16`) sit above sage backgrounds (`#F4F6EF` / `#101511`). The weekly chart and the home pulse use the primary color in both themes.
- `ContextualHelpAndThemeTest` checks that the tested text and semantic chip pairs meet the 4.5:1 contrast target in light and dark modes, including settings cards and the tertiary palette.
- Every semantic family pairs color with an invariant geometric shape (`●` Calma, `◆` Atención, `▲` Energía, `◐` Fatiga, `■` Estrés e inquietud, `✚` Malestar físico) plus spoken category labels.

## Inicio y ajustes

- «Análisis» y «Guía de práctica» quedan a la vista en Inicio. «Compartir instalador» está dentro de Ajustes junto a las opciones de privacidad y respaldo.
- El atajo «Usar 5 min en el registro» rellena la duración y desplaza la pantalla al formulario. El usuario guarda la sesión con «Guardar sesión».
- Las duraciones predefinidas se reparten en filas según el ancho disponible. «Otra» y el campo de duración personalizada quedan en el mismo grupo.
- El pulso semanal expone el nombre completo y el estado de cada día a TalkBack. Los modos de registro pueden ocupar varias líneas y las acciones principales conservan un área táctil de al menos 48 dp.

## Adaptive Launcher Icon Selection

Three candidate adaptive SVGs (`108dp` viewport, strict centered `66dp` safe zone) were generated locally and evaluated across Circle, Squircle, and Rounded masks on both Light (`#F4F6F5`) and Dark (`#121413`) wallpapers:

| Candidate | Foreground/Background | Secondary/Background | Light Wallpaper Edge | Dark Wallpaper Edge | Decision |
| --- | --- | --- | --- | --- | --- |
| A: Ancla Serenidad Orgánica | `6.82:1` | `5.02:1` | `6.56:1` | `2.60:1` | **Selected** |
| B: Pulso y Ancla Concéntrica | `13.01:1` | `7.77:1` | `13.17:1` | `1.29:1` | Rejected (blends on dark wallpaper) |
| C: Horizonte Quieto Claro | `9.87:1` | `5.19:1` | `1.13:1` | `15.13:1` | Rejected (blends on light wallpaper) |

Candidate A was refined and consolidated as the official vector adaptive icon (Sprint UX-8):
- `app/src/main/res/drawable/ic_launcher_background.xml`: Fondo con gradiente profundo (`#101C24` a `#172A38`) y sutil curvatura zen.
- `app/src/main/res/drawable/ic_launcher_foreground.xml`: Trazo vectorial limpio, minimalista y profesional del ancla y arco de respiración en turquesa (`#4DB6AC`), sin textos ni rasterizados, centrado en la zona segura adaptativa de 66dp.
- `app/src/main/res/drawable/ic_launcher_monochrome.xml`: Versión de un solo tono (`#FF000000`) para Material You / Themed Icons en Android 13+.
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml`: Configuración adaptativa API 26+.
- `app/src/main/res/mipmap-anydpi-v33/ic_launcher.xml` & `ic_launcher_round.xml`: Configuración adaptativa con soporte monocromático API 33+.
- `app/src/main/AndroidManifest.xml`: Configuración unificada con `android:icon="@mipmap/ic_launcher"` y `android:roundIcon="@mipmap/ic_launcher"`.
