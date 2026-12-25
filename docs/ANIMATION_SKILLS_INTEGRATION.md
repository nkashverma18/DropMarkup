# Cool Gits animation skills integration

Source: `reference/CoolGits-animation-skills.zip` (provided with the DropMarkup brief).

The source skill pack targets Jetpack Compose. DropMarkup's app UI remains Kotlin + XML / Android Views, so the interaction ideas were adapted rather than converting the application to Compose.

## Adapted in native Android Views

- Jelly magnetic action button: `JellyActionView` uses quarter-distance finger follow, horizontal tilt, press squash, spring return and optional 1,200 ms hold-to-confirm fill.
- Hold-to-confirm: used for destructive project deletion.
- Button loading state: `LoadingActionView` prevents duplicate build taps and reflects build-in-progress state.
- Skeleton pulse: `SkeletonBlock` is available for asynchronous loading placeholders and stops its animator when detached.
- Drifting radial lights: `SourceLightView` uses a 7-second reversing motion with two subtle radial lights; it is used behind the Home screen.
- Sliding pill navigation: `SlidingPillNavigation` animates the selected tab and supports tap and horizontal swipe.
- Staggered entrance: project cards use a 60 ms per-item stagger, capped at item six.
- Finger tilt: tappable project cards tilt toward touch and spring back.
- Squash toggle: settings motion switch animates its thumb with a stretch during travel.
- Expanding search: Projects search begins as a compact search control and expands to reveal the input.
- Page transition: tab content fades and slides in from the right.
- Motion preference: the Settings switch persists a global motion preference; motion helpers and canvas RGB animation respect it.

## Deliberately not copied literally

- The source Sapphire/Cornflower/Cyan palette is not used because DropMarkup's design brief explicitly prohibits the typical neon blue/purple palette. DropMarkup uses warm neutral surfaces and a restrained terracotta accent.
- Liquid-glass refraction is not included in the interface because the brief rejects glassmorphism and the source effect requires API 33+ AGSL. A basic translucent capsule would not be the same effect, so it is not falsely presented as integrated.
- The two Python video-transition skills are promotional-video rendering recipes, not native Android UI or website animation features. They are retained in the reference ZIP but not represented as app features.

## Website animation engine

The exported site uses a self-contained JavaScript/CSS engine (no external CDN requirement). It includes the requested text, image and button animation presets, scroll-into-view triggers, gradient animation, and carousel interaction modes. The supplied Compose skill pack supplements native app motion; it does not replace the website animation requirements.
