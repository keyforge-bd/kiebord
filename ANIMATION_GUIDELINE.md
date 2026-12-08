# Kiebord Animation Guideline

## Principle
- Animation kajer jonno, sajanor jonno na. Prottek animation user-ke bujhabe ki holo.
- Ekbare ekta jinish norbe. Dui jaygay eksathe norle chokh haray.
- Choto animation druto (120-180ms), panel khula-bondho majhari (220-300ms), er beshi hole slow lage.
- Easing: ashar somoy ease-out (druto shuru, aste shesh), jawar somoy ease-in. Linear kokhono na.
- Distance choto: panel slide 8-16dp, key popup scale 1.0 theke 1.15.
- Keyboard key chapte deri hobe na — animation input block korbe na, key sathe sathe kaj korbe.
- Theme bodlale animation-er rong adaptive, fixed rong na.
- Reduced motion setting thakle animation bondho/choto hobe.

## Panel (emoji, clipboard, text editing, number pad, toolbar drawer)
- Khula: niche theke halka slide + fade, 240ms ease-out.
- Bondho: ulto dike slide + fade, 180ms ease-in.
- Panel bodol: purono fade out, notun fade in — lafabe na, height jump korbe na.
- Toolbar drawer: icon-gulo por por halka stagger (proti 20ms) asbe.

## Key
- Chaple key popup upore boro hoye uthbe (scale + fade, 120ms), charle muche jabe (80ms).
- Key press feedback: halka scale down 0.97, 60ms — deri na.
- Long-press popup: angul-er kache thakbe, screen-er baire jabe na.

## Translator / suggestion
- Translator bar khula: slide down + fade 200ms.
- Suggestion word bodol: fade, slide na — porar somoy norbe na.
- Cursor blink: 530ms on/off, smooth fade.

## Voice / resize overlay
- Voice bar: gradient aste aste norbe, chokhe lagbe na.
- Resize slider overlay: fade in 150ms, chere dile 600ms por fade out.

## QC
- Prottek animation video reference-er timing-er sathe miliye check.
- 60fps-e jank ache kina — frame drop hole animation choto koro.
- Feature bhangbe na: animation bosanor por typing, backspace, translator, panel shob test.
- Ekta animation thik na hole seta bad, baki-gulo thakbe.
