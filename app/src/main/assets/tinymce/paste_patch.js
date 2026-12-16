/**
 * TinyMCE paste_preprocess — الإصلاح الصحيح لمشكلة إفراغ محتوى اللصق.
 *
 * المشكلة الشائعة في تطبيق الدراسة:
 *     paste_preprocess: function (plugin, args) { args['content'] = ''; }
 * هذا يمنع اللصق تماماً.
 *
 * الاستبدال: يسمح بالمحتوى المصرح به بعد تنظيفه، مع احترام سياسة الاختبار.
 */
(function (global) {
  'use strict';

  var Sanitizer = global.StudyPasteSanitizer;
  if (!Sanitizer) throw new Error('StudyPasteSanitizer must be loaded before paste_patch.js');

  var DEFAULT_POLICY = {
    allowPaste: true,      // false during secure exam sections
    allowHtml: true,       // false → paste as plain text (lines preserved as <br>)
    maxChars: 20000,
    onBlocked: null        // callback(reason) for UI notification
  };

  /**
   * Install the fix into a TinyMCE editor instance.
   * @param editor TinyMCE editor instance (tinymce.activeEditor or from init callback)
   * @param policy optional overrides of DEFAULT_POLICY
   */
  function installStudyPasteFix(editor, policy) {
    var p = {};
    for (var k in DEFAULT_POLICY) p[k] = DEFAULT_POLICY[k];
    for (var k2 in (policy || {})) p[k2] = policy[k2];

    editor.settings.paste_preprocess = function (plugin, args) {
      if (!p.allowPaste) {
        args.content = '';
        if (p.onBlocked) p.onBlocked('policy');
        return;
      }
      var content = String(args.content == null ? '' : args.content);
      if (content.length > p.maxChars) {
        content = content.slice(0, p.maxChars);
      }
      if (p.allowHtml) {
        args.content = Sanitizer.sanitizeHtml(content);
      } else {
        args.content = Sanitizer.escapeHtml(Sanitizer.toPlainText(content));
      }
      if (args.content === '' && p.onBlocked) p.onBlocked('empty-after-sanitize');
    };

    // keep paste_as_text off so the sanitized HTML keeps its formatting
    if ('paste_as_text' in editor.settings) editor.settings.paste_as_text = false;
    return editor;
  }

  global.StudyPasteFix = {
    install: installStudyPasteFix,
    DEFAULT_POLICY: DEFAULT_POLICY
  };
})(typeof window !== 'undefined' ? window : globalThis);
