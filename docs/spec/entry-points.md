# Public entry points

Nathan chose this list on 2026-12-17.

This file lists six public entry points. Each counted line names one plugin.xml element id and one rule. The rule texts stay DRAFT. This file does not approve a rule.

The editor element is at plugin.xml line 57. The id attribute is on line 61. The entry id is `net.terraarch.TerraArchEditor` and the rule is `editor.file-types`.

The problem marker type is at plugin.xml line 27. The entry id is `net.terraarch.problemmarker` and the rule is `editor.markers`.

The marker resolution element is at plugin.xml line 78. The element has no id attribute. The class name on line 80 is the entry id. The entry id is `net.terraarch.quickfix.QuickFixer` and the rule is `quickfix.versions`.

The content assist element is at plugin.xml line 335. The element has no id attribute. The class name on line 336 is the entry id. The entry id is `net.terraarch.proposals.ContentAssistProcessor` and the rule is `assist.time-limit`.

The outline page factory is at plugin.xml line 286. The element has no id attribute. The class name on line 288 is the entry id. The entry id is `net.terraarch.outline.OutlineFactory` and the rule is `outline.view`.

The command Jump To Definition is at plugin.xml line 172. The id attribute is on line 176. The entry id is `tf.refactor.tools.commands.jumpto` and the rule is `menu.jump-to-def`.
