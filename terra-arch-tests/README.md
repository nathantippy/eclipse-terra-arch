# Workbench test for editor file types

This module is an Eclipse test plugin. Tycho Surefire runs it in the `integration-test` phase. `mvn verify` runs that phase. `mvn package` does not.

The test starts the Eclipse workbench application `org.eclipse.ui.ide.workbench`. It needs a display. On a machine with no screen, start Xvfb first.

From the repository root:

```bash
tools/ui-test-xvfb.sh
```

That script starts a private Xvfb, runs `mvn -B verify`, and stops Xvfb on exit.

Plain `mvn -B package` does not run this test, so it does not need a display.

The GitHub workflow `.github/workflows/maven.yml` runs `mvn -B package` on `ubuntu-latest`. That command still builds this module, and it does not run the workbench test. To run the test in that workflow, use a display and the verify phase. Do not edit the workflow in this change. The command is:

```bash
xvfb-run -a mvn -B verify
```

`ubuntu-latest` needs the `xvfb` package for that command. `xvfb-run` is in that package.
