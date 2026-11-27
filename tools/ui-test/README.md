# TA-REL-04 editor UI test

- `ta-rel-04-ui-test.sh TAG LAUNCHER DISPLAY`: imports a test project and checks
  highlight, markers, .tofu, .tftest.hcl, terragrunt.hcl (must open as plain text),
  an extra `}` and an open string. Writes screenshots and steps.log.
- `ta-rel-04-open-file.sh TAG LAUNCHER DISPLAY`: product File > Open File test.
- Run only on a private Xvfb (the script starts one). It needs Xvfb, xdotool and ImageMagick.
- Presets: a fresh workspace (no "older version" prompt), and
  `-Dorg.eclipse.oomph.setup.donate=false` in the eclipse.ini of the test install
  (no "Sponsor the Eclipse IDE" view on 2026-06 and later).
- The output folder is set by `R=` at the top. Change it for your machine.
- Status: the import flow passed on 2025-03 (round 2 pilot). Not yet run on the other versions.
