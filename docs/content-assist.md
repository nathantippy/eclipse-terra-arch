# Content assist (Ctrl+Space)

Press Ctrl+Space in a `.tf` or `.tofu` file, or type a dot (the popup also opens while you type), to get names for a reference.

## What it shows

| You type | Ctrl+Space shows | Example |
|---|---|---|
| `var.` | variable names of the whole folder | `var.` gives `region` - `string - AWS region` |
| `local.` | local value names (all `locals` blocks of the folder) | `local.` gives `prefix`, `tags` |
| `module.` | module names | `module.` gives `net` |
| `module.net.` | outputs of that module | `module.net.` gives `vpc_id`, `subnet_ids` |
| `data.` | data source types (project, and provider schema) | `data.` gives `aws_ami.` |
| `data.aws_ami.` | names of that data source in the folder | `ubuntu` |
| `data.aws_ami.ubuntu.` | attributes of that data source | `id`, `name`, `most_recent` |
| `aws_s3_bucket.` | resource names of that type in the folder | `logs`, `data` |
| `aws_s3_bucket.logs.` | attributes of that resource | `arn`, `bucket`, `versioning` |
| `aws_s3_bucket.logs.versioning.` | attributes of a nested block (also `versioning[0].`) | `enabled` |
| `aws_s3` (no dot) | resource types and `var.`, `local.`, `module.`, `data.`, ... | `aws_s3_bucket.` |
| `each.` `count.` `path.` `terraform.` | the fixed names | `each.key`, `count.index` |
| `self.` inside a resource | attributes of that resource | |

It works inside `${ }` in strings. It does not offer anything in comments, in plain strings or in heredoc text.

Names come from **all** `.tf` and `.tofu` files in the folder of the open file. The open file is read
from the editor, so names that are not saved yet are included. Other files are read from disk (cached
by time stamp).

## Where attribute names come from

1. **Provider schema (best).** `tofu providers schema -json` (or `terraform providers schema -json` if
   tofu is not installed) is run in the project folder, in a background thread, **only if the folder is already
   initialized** (it has a `.terraform` folder). TerraArch **never runs `init`** and never uses the network.
   The result is cached in memory and in the plugin state folder (`schema-cache`), keyed by the lock file and
   the providers folder, so it is read again only after `init` changes them.
   The first Ctrl+Space just after opening a big project may still use the fallback below, because the schema
   (AWS is large) loads in the background. The load starts when the file opens.
2. **Fallback, no schema.** The attributes that the project already sets in blocks of that type, the attributes
   that the project already reads (`type.name.attr`), and the built-in `id`.
3. A message is shown in the status line when nothing can be offered (for example "not initialized").

Module outputs: for a local module (`source = "./x"`) the output names are read from its folder. For a registry or
git module they are read from the folder in `.terraform/modules/modules.json` after `init`. Without `init` there is
nothing to read, and the status line says so.

## Preferences

- Window > Preferences > Terra Architect > Content Assist: "tofu or terraform program" (default empty: look in PATH,
  `~/.local/bin`, `/usr/local/bin`, `/usr/bin`). It is used only to read provider schemas.
- Auto activation is the normal Eclipse setting for generic editors: Window > Preferences > General > Editors >
  Text Editors > Generic Editor > Content Assist. "Enable auto activation" off means Ctrl+Space only.
  "Enable auto activation on typing" off means the popup opens only after `.` or `_`. The defaults are on, so the
  popup opens while you type.

## Speed and design

The parse of the whole file on every key press is unchanged. Content assist does not wait for that parse. It scans the
text in front of the cursor and reads names from small cached indexes. Measured: under 1 ms on a small project, a median of
4 ms (p95 6 ms) on a project with 2000 resources and 2000 variables. The schema is never loaded on the UI thread.

## Code

- `net.terraarch.assist` has no Eclipse dependency: `HclLexer`, `FileSymbols`, `ProjectSymbols`, `Schema`, `SchemaJson`,
  `TofuSchemaSource`, `CompletionEngine`.
- `net.terraarch.proposals.ContentAssistProcessor` turns the result into proposals. Positions that the engine does not own
  (names in provider blocks and so on) still use the older tokenizer based proposals.
- Unit tests: `mvn -B -o -f tools/assist-test/pom.xml test` (no Eclipse needed).
- UI test: `tools/ui-test/ta-assist-ui-test.sh TAG LAUNCHER DISPLAY [auto|dotonly|manual]` (private Xvfb only).
- Debug: start Eclipse with `-vmargs -Dterraarch.assist.trace=/path/file.log` to log every call (offset, time, count).

## Limits

- Names of other open editors that are not saved are not used (the open file is).
- Function names, block argument names and `for` loop variables are not completed yet.
- Attributes of `var.x.` (object variables) and `local.x.` are not completed.
- A registry module that is not initialized has no outputs offered.
- The schema is read once per `init` state. Run `tofu init` (outside TerraArch) to refresh it.
