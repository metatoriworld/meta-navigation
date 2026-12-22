# META NAV v0.9.2-stock validation

Official Kakao Directions SDK with UI remains pinned to 1.12.8-hotfix06. The former custom-navigation main branch is unchanged.

- Android system insets are explicitly managed by the window. The pinned SDK has a private statusbarHeight, despite the public reference, so the internal blue heading spacing is unchanged pending a supported API.
- A temporary app switch no longer ends the SDK guidance. The documented SDK lifecycle is forwarded, background update enabled, and a user-started location foreground service maintains eligibility for background location.
- On explicit navigation exit or activity destruction the foreground service and guidance are stopped. Process termination is not automatically recovered.
- GPS prewarms on the visible search screen only, rejects mocked/inaccurate/stale fixes, and is cancelled before SDK guidance. A cancellable wait is used if no valid fix exists.
- Destination lookup uses Android Geocoder (not Kakao place search). Route priority and route preview use the Kakao SDK's actual results; ETA = current device time plus SDK remaining route estimate in seconds. It is not promised to match the consumer Kakao Navi app.
- No changes to official guidance algorithms, safety alerts, map matching, audio, route rendering, or custom skin.

## Device validation (not implied by build)
1. Install the signed test APK and register its actual certificate hash for package com.metatoriworld.metanavigation.stock.
2. Parked outdoors: authenticate, verify safety mode and route mode, top inset and rotation/folding. Compare same destination, start and route preference to consumer app.
3. Start a route while parked. Switch apps and return using the app icon or notification. Verify route persists and live GPS, voice, and ETA resume. Background voice depends on SDK and Android behavior; verify separately.
4. End from official UI and from Android back; confirm notification disappears, and restart route and safety mode.
5. Test no GPS, cancellation, permission denied, route failure and process termination. Do not use as sole real navigation before validation.
