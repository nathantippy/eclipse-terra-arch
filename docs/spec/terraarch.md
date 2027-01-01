# Terra Architect behavior spec

Status: APPROVED, 2026-12-18. Approved by Nathan Tippy. Version: 1.3.0.
Scope: the Eclipse plugin (this repo, `terra-arch/src/main`) and the parser library
(repo terraform-accumulator, `accumulator/src/main`, shipped as `terra-arch/lib/terraform-parser.jar`).
Tags: `r[impl <id>]` marks the owner code. `r[verify <id>]` marks a behavior test.
Changes: 2026-12-30. Version 1.3.0 adds r[module.git-source] for issue 15.
Changes: 2026-12-30. Version 1.3.0 adds r[registry.long-key] for issue 16.
Changes: 2027-01-01. Version 1.3.0 adds *.tfquery.hcl to r[editor.file-types], and adds r[parse.language-syntax] and r[assist.top-keywords] for issues 5 and 6.
Changes: 2027-01-01. Version 1.3.0 adds *.policy.hcl to r[editor.file-types], adds r[parse.policy-files], and adds the policy blocks to r[assist.top-keywords] for issue 6.
Status command: `tools/spec-status.sh` (see the end of this file).

## Editor and file types

r[editor.file-types]
The plugin opens files with the extensions .tf, .tofu, .tpl, .tfvars, and the names *.tftest.hcl, *.tofutest.hcl, *.tfquery.hcl and *.policy.hcl, in the Terra Architect editor.

r[editor.markers]
The plugin shows each parse error of a file as a problem marker on the line of the error.

r[editor.json]
The editor opens *.tf.json and *.tofu.json files with syntax colors from JsonConfigReader, problem markers from MarkerSpecs.specsForJson, outline rows from the shared module index, completion from .tf and .tofu files to JSON names, completion inside JSON files (root block keys, ${...} and %{...} template expressions, and direct-reference strings, with no proposals in plain strings or "//" comments), Jump To Definition from .tf and from inside JSON files, Rename Field across HCL and JSON files, including when the caret is inside a JSON file, and the required_version and required_providers version quick fixes inside JSON files. Rename and the version quick fixes use exact byte-to-char edits with JSON string escaping and make zero edits on malformed JSON.

## Parser (terraform-accumulator)

r[parse.full-run]
For a valid file, ParseBuffer.tokenizeDocument reads each input byte and returns true.

r[parse.clean-paint]
For a valid file, the editor shows no marker and no red token.

r[parse.no-size-cap]
ParseBuffer.tokenizeDocument copies the input bytes into a power-of-two byte buffer. The method sets no maximum byte length.

r[parse.refuse-unclosed]
For a block with no closing brace, ParseBuffer.tokenizeDocument returns false or shows one or more markers.

r[parse.deterministic]
Two parses of the same text give the same result, the same markers and the same red tokens.

r[parse.no-throw]
ParseBuffer.tokenizeDocument does not throw to the caller for any byte input. On an internal error it logs the error and returns false.

r[parse.known-names]
The parser does not paint a valid name red. This includes provider names from required_providers, provider aliases, dynamic block iterators, and command = plan or apply in a run block.

r[parse.language-syntax]
The parser accepts the language additions of OpenTofu 1.11 to 1.13 and Terraform 1.12 to 1.17 with no marker. An output block accepts deprecated and type. A lifecycle block accepts the action_trigger block. The top-level blocks language, action and list are block keywords, and action and list take two labels. A *.tfquery.hcl file is a configuration file and is indexed.

r[parse.policy-files]
The parser reads Terraform policy files named *.policy.hcl, *.tf.json and *.tofu.json. Such a file is a configuration file and is indexed. The top-level block keywords are policy with no label, input with one label, and resource_policy, provider_policy and module_policy with two labels. The parser marks a block with a different number of labels. policy accepts required_providers, terraform_config and plugins. input accepts type, description, default, sensitive and nullable. resource_policy, provider_policy and module_policy accept enforce, enforcement_level, filter and locals. resource_policy also accepts operations. The parser marks any other attribute directly inside these blocks. The parser accepts the core:: function names listed in the HashiCorp policy functions reference. A nested block inside another block can have the same name as a policy block, such as input. The parser does not apply the policy label counts to that nested block.

r[parse.json-config]
The parser reads Terraform and OpenTofu JSON configuration files named *.tf.json and *.tofu.json. Such a file is a configuration file and is indexed, except override files named override.tf.json, *_override.tf.json, override.tofu.json, and *_override.tofu.json. A *.tofu.json file hides a *.tf.json file with the same base name in the same folder. JsonConfigReader reads the JSON stream through Pronghorn JSONStreamParser and JsonConfigVisitor, checks JSON grammar, indexes all root block definitions and module sources, and scans expressions, templates, directives, and direct-reference arguments for references. Unknown root blocks do not cause an error and stream past with their JSON grammar still checked. Escaped JSON names store the decoded name and keep their original byte span. JsonConfigReader.read does not throw to the caller for any byte input.

r[parse.json-limits]
JsonConfigVisitor allocates fixed buffers at construction and never grows them. The fixed limits are 256 bytes for keys, labels, referenced names, and module sources, nesting depth 32, file size 4 MiB, 1,024 definitions per file, and 4,096 references per file. Other string values stream past with no length limit. When an input exceeds a fixed limit, JsonConfigReader logs a warning, reports the rejection through JsonConfigSink.onError, clears any partial index entries for that file, and returns false.

r[module.git-source]
StructureDataModuleProposals resolves a git module source to the checked out module. A git source starts with git::, github.com/, https://github.com/, or git@. This includes the SCP ssh form git@host:org/repo.git, git::ssh:// URLs, and git::https:// URLs on a custom host. The lookup removes a ?ref= query and checks out that ref. The lookup removes a //subdir path from the clone URL and indexes that subdir inside the checkout. The // of the scheme and the third slash of file:/// are not a subdir. When the subdir is not a folder, the module is not indexed. A registry source such as hashicorp/consul/aws is not a git source.

r[registry.long-key]
ProvidersCapture implements JSONVisitor directly. It does not extend JSONVisitorAdapter. The constructor allocates fixed 256-byte buffers for the name, the text, and the path, and a fixed array-index stack of depth 16. Nothing grows or is allocated after construction. A key longer than 256 bytes, a path longer than 256 bytes, a needed value longer than 256 bytes, or an array depth greater than 16 is not supported. A needed value is the id, namespace, name, source, or tier of a provider, or the next page path. The reader logs that rejection and throws RegistryJsonNotSupportedException. Any other value, such as a description, streams to a consumer that discards the bytes and has no length limit. ProvidersCapture does not store the description, and ProviderRecord.toString identifies the provider by namespace, name, and source. GenerateProviderList.collectProviders does not return a partial provider list for that rejection. A network failure still returns the earlier rows. The reader rejects bad JSON with UnsupportedOperationException.

## Content assist

r[assist.time-limit]
Content assist returns in 250 ms or less. When the work does not stop in 250 ms, content assist returns the fallback list.

r[assist.var-names]
After `var.`, content assist lists the variable names from the .tf and .tofu files in the module folder. This includes the unsaved text of the current file.

r[assist.code-only]
Content assist returns no proposal inside a comment, inside a plain string, or at an argument name.

r[assist.lexer-no-throw]
HclLexer.scan does not throw for a non-null character sequence.

r[assist.schema-probe]
The plugin runs tofu with the arguments providers, schema, and -json. When tofu is absent, it runs terraform with the same arguments. It uses the private probe folder when the folder exists. Otherwise it uses the project folder. It never runs init, plan, or apply. It does not open the backend or the state of the project.

## Outline, rename and quick fix

r[assist.top-keywords]
When a block is left open while typing, HclLexer closes it at a new top-level block that starts in column 0. The top-level block keywords for this recovery are resource, data, variable, output, module, locals, provider, terraform, moved, import, removed, check, ephemeral, action, list, language, policy, resource_policy, provider_policy, module_policy and input.

r[outline.path-marks]
The outline marks each container on the path from the file to the active item. A loop in the data does not stop the search. The search stops after 150 ms and keeps the marks found so far.

r[rename.references]
The command Rename Field changes the name at the declaration and at each reference in the module folder.

r[quickfix.versions]
The Terraform version quick fix writes one of these constraints: ~> 1.0.0, ~> 0.15.0, ~> 0.14.0, ~> 0.13.0, or ~> 0.12.0. The provider version quick fix reads .terraform.lock.hcl in the module folder or the project root. When no lock file names the provider, it uses the versions from StorageCache.

r[menu.jump-to-def]
The command Jump To Definition opens the file that declares the name at the cursor. It selects the declaration.

r[rename.batch]
The command Batch Rename changes a set of names in one operation. It changes each declaration and each reference in the module folder.

r[outline.view]
The Terra Architect outline view shows the blocks of the module as a tree. A selection in the tree selects the block in the editor.

## Glossary

marker: a problem marker that the plugin shows on a line of a file.

red token: a token that the parser gives the color TypeColors.UNDEFINED, which the editor paints red.

module folder: the folder that ModuleFolders.configFolderFor returns for a file.

block: a construct with a type, zero or more labels, and a body in braces.

declaration: the place that defines a name, for example a variable block.

quick fix: an action that the editor offers for a problem marker and that changes the text.

fallback list: the empty proposal array that content assist returns when the work does not stop in 250 ms.

content assist: the proposals that the editor shows when the user presses Ctrl+Space or types a dot.

parse error: an error that the parser finds in a file.

valid file: a file that the parser reads to the end with no parse error.

## Status

Run `tools/spec-status.sh <accumulator-repo>`. It prints one line for each rule: the rule id, the owner files, the verify files, and `ok`, `no-owner` or `no-test`.
It exits 1 when a rule has no owner or no test.
