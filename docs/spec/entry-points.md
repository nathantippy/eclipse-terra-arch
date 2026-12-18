# Public entry points

Nathan approved the list of 8 on 2026-12-18.

This file lists eight public entry points. Each counted line names one plugin.xml element id and one rule.

The Eclipse preference page (TerraArchPreferences) and the perspective (net.terraarch.perspective) are UI layout elements, not behavior entry points, so they are not counted in E.

The editor element is at plugin.xml line 57. The id attribute is on line 61. The entry id is `net.terraarch.TerraArchEditor` and the rule is `editor.file-types`.

The problem marker type is at plugin.xml line 27. The entry id is `net.terraarch.problemmarker` and the rule is `editor.markers`.

The marker resolution element is at plugin.xml line 78. The element has no id attribute. The class name on line 80 is the entry id. The entry id is `net.terraarch.quickfix.QuickFixer` and the rule is `quickfix.versions`.

The content assist element is at plugin.xml line 342. The element has no id attribute. The class name on line 344 is the entry id. The entry id is `net.terraarch.proposals.ContentAssistProcessor` and the rule is `assist.time-limit`.

The outline page factory is at plugin.xml line 294. The element has no id attribute. The class name on line 296 is the entry id. The entry id is `net.terraarch.outline.OutlineFactory` and the rule is `outline.view`.

The command Jump To Definition is at plugin.xml line 172. The id attribute is on line 176. The entry id is `tf.refactor.tools.commands.jumpto` and the rule is `menu.jump-to-def`.

The command Rename Field is at plugin.xml line 177. The id attribute is on line 180. The entry id is `tf.refactor.tools.commands.rename` and the rule is `rename.references`.

The command Batch Rename is at plugin.xml line 181. The id attribute is on line 184. The entry id is `tf.refactor.tools.commands.rename.batch` and the rule is `rename.batch`.
