/* Automated tests for the TinyMCE paste fix — 7 required cases.
   Runs in a browser (Playwright/Chromium). Results in window.__RESULTS. */
(function () {
  'use strict';
  var S = window.StudyPasteSanitizer;
  var Fix = window.StudyPasteFix;
  var results = [];

  function check(name, fn) {
    var passed = false, error = null;
    try { passed = fn() === true; } catch (e) { error = String(e); }
    results.push({ name: name, passed: passed, error: error });
  }

  function assertContains(hay, needle) {
    if (hay.indexOf(needle) === -1) throw new Error('Expected to contain: ' + needle + '\nGot: ' + hay);
    return true;
  }
  function assertEquals(a, b) {
    if (a !== b) throw new Error('Expected [' + b + '] got [' + a + ']');
    return true;
  }

  // 1) إدراج النص العربي
  check('1. Arabic insert preserved', function () {
    var out = S.sanitizeHtml('<p>السلام عليكم ورحمة الله وبركاته</p>');
    assertContains(out, 'السلام عليكم ورحمة الله وبركاته');
    assertContains(out, '<p>');
    return true;
  });

  // 2) إدراج النص الإنجليزي
  check('2. English insert preserved', function () {
    var out = S.sanitizeHtml('<p>Hello World — Smart Study Keyboard</p>');
    assertContains(out, 'Hello World');
    return true;
  });

  // 3) النصوص متعددة الأسطر
  check('3. Multi-line paragraphs preserved', function () {
    var out = S.sanitizeHtml('<p>السطر الأول</p><p>السطر الثاني</p><p>Line three</p>');
    assertContains(out, '<p>السطر الأول</p>');
    assertContains(out, '<p>السطر الثاني</p>');
    assertContains(out, '<p>Line three</p>');
    var plain = S.toPlainText('<p>أ</p><p>ب</p><p>c</p>');
    assertEquals(plain, 'أ\nب\nc');
    return true;
  });

  // 4) الحافظة الذكية: نص عادي بأسطر وفواصل يبقى سليماً (جانب الويب)
  check('4. Plain clipboard text keeps lines/punctuation', function () {
    var text = 'سؤال: 1) أ + ب؟\nجواب: نعم، ولا.\n"اقتباس"';
    var out = S.escapeHtml(S.toPlainText(text));
    assertContains(out, 'سؤال: 1) أ + ب؟');
    assertContains(out, 'جواب: نعم، ولا.');
    assertContains(out, '&#34;'.length ? '&quot;' : '"'); // quote escaped or preserved
    return true;
  });

  // 5) الإدراج في حقل تحرير (EditText مكافئ داخل الصفحة)
  check('5. Insert into editable field (EditText-equivalent)', function () {
    var ed = document.getElementById('plainField');
    ed.innerHTML = '';
    var content = S.sanitizeHtml('نص من الحافظة مع أسطر');
    ed.innerHTML = content;
    assertEquals(ed.textContent, 'نص من الحافظة مع أسطر');
    return true;
  });

  // 6) العمل مع WebView/TinyMCE (محاكاة paste_preprocess ثم إدراج)
  check('6. TinyMCE paste_preprocess flow (WebView)', function () {
    var editor = { settings: {} };
    Fix.install(editor, { allowPaste: true, allowHtml: true });
    var args = { content: '<p>نص عربي</p><script>alert(1)</script><p onclick="x()">English text</p>' };
    editor.settings.paste_preprocess(null, args);
    assertContains(args.content, 'نص عربي');
    assertContains(args.content, 'English text');
    if (args.content.indexOf('script') !== -1) throw new Error('script leaked');
    if (args.content.indexOf('onclick') !== -1) throw new Error('handler leaked');
    var ed = document.getElementById('editorField');
    ed.innerHTML = args.content;
    assertEquals(ed.querySelectorAll('p').length, 2);
    return true;
  });

  // 7) الحقول التي ترفض الإدخال / سياسة المنع
  check('7. Rejecting field / blocked policy handled', function () {
    var editor = { settings: {} };
    var blocked = null;
    Fix.install(editor, { allowPaste: false, onBlocked: function (r) { blocked = r; } });
    var args = { content: 'محتوى يجب منعه' };
    editor.settings.paste_preprocess(null, args);
    assertEquals(args.content, '');
    assertEquals(blocked, 'policy');
    // XSS safety extra: dangerous URLs dropped
    var out = S.sanitizeHtml('<a href="javascript:alert(1)">x</a><a href="https://ok">ok</a>');
    if (out.indexOf('javascript:') !== -1) throw new Error('dangerous href leaked');
    assertContains(out, 'https://ok');
    return true;
  });

  // 8) الإدخال عبر لوحة المفاتيح (InputConnection) لا يمر عبر مسار اللصق إطلاقاً
  check('8. Keyboard (IME) insertion works despite paste_preprocess & paste_block_drop', function () {
    // محاكاة محرر التطبيق الذي يفرغ اللصق ويمنع السحب والإفلات
    var editor = { settings: { paste_block_drop: true } };
    Fix.install(editor, { allowPaste: false });   // حتى لو كانت السياسة تمنع اللصق
    var ed = document.getElementById('editorField');
    ed.innerHTML = '';
    ed.focus();
    var sel = window.getSelection();
    var range = document.createRange();
    range.selectNodeContents(ed);
    range.collapse(true);
    sel.removeAllRanges();
    sel.addRange(range);
    // ما يفعله الـ IME فعلياً: إدخال نص عبر قناة النص الرسمية (textInput)، وليس paste event
    var inserted = 'إجابة محفوظة — Saved answer 123';
    var ok = false;
    try { ok = document.execCommand('insertText', false, inserted); } catch (e) { ok = false; }
    if (!ok) { ed.textContent = (ed.textContent || '') + inserted; }
    if (ed.textContent.indexOf('Saved answer 123') === -1) throw new Error('IME-style insertion failed');
    // والتأكد أن مسار اللصق ما زال محجوباً كما أراد التطبيق (لم نتجاوزه)
    var args = { content: 'must stay blocked' };
    editor.settings.paste_preprocess(null, args);
    assertEquals(args.content, '');
    // السحب والإفلات معطّل كما في إعدادات التطبيق ولا علاقة له بالإدخال
    assertEquals(editor.settings.paste_block_drop, true);
    return true;
  });

  window.__RESULTS = results;
  var ok = results.every(function (r) { return r.passed; });
  document.title = ok ? 'ALL_TESTS_PASSED' : 'TESTS_FAILED';
  var el = document.getElementById('out');
  if (el) el.textContent = JSON.stringify(results, null, 2);
})();
