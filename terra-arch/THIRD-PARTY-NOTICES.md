# Third-party notices

## H2 Database Engine

- Name: H2 Database Engine
- Version: 2.5.252
- Home: https://h2database.com
- License: Mozilla Public License 2.0 and Eclipse Public License 1.0
- License pages: https://www.mozilla.org/en-US/MPL/2.0/ and https://opensource.org/licenses/eclipse-1.0.php

The jar `h2-2.5.252.jar` has no license file inside it. Its manifest sets `Bundle-License` to https://h2database.com/html/license.html. The Maven pom next to that jar names the two licenses above.

The Eclipse plug-in loads H2 from `lib/terraform-parser.jar`. That jar embeds the `org.h2` classes. This copy sits in the plug-in project so the PDE build can ship the notice. The same text is at the repository root.
