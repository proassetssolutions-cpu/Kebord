/**
 * Study Paste Sanitizer — تنظيف HTML اللصق بشكل آمن مع الحفاظ على النص.
 * Works in browsers (TinyMCE runs in the page context).
 * No dependencies. Keeps Arabic/English text, paragraphs and line breaks.
 * Removes scripts, event handlers, styles, iframes, and dangerous URLs.
 */
(function (global) {
  'use strict';

  var ALLOWED_TAGS = {
    p: [], br: [], strong: [], b: [], em: [], i: [], u: [], s: [],
    ul: [], ol: [], li: [], h1: [], h2: [], h3: [], h4: [], blockquote: [],
    pre: [], code: [], span: [], a: ['href', 'title'],
    table: [], thead: [], tbody: [], tr: [],
    td: ['colspan', 'rowspan'], th: ['colspan', 'rowspan']
  };

  function isSafeUrl(value) {
    var v = String(value || '').trim().toLowerCase();
    if (v.indexOf('javascript:') === 0 || v.indexOf('vbscript:') === 0 || v.indexOf('data:') === 0) return false;
    return v.indexOf('http://') === 0 || v.indexOf('https://') === 0 ||
           v.indexOf('mailto:') === 0 || v.indexOf('#') === 0 || v.indexOf('/') === 0;
  }

  function escapeText(s) {
    return String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;')
      .replace(/>/g, '&gt;').replace(/"/g, '&quot;').replace(/'/g, '&#39;');
  }

  function serialize(node) {
    if (node.nodeType === Node.TEXT_NODE) return escapeText(node.nodeValue);
    if (node.nodeType !== Node.ELEMENT_NODE) return '';
    var tag = node.tagName.toLowerCase();

    // Forced removals (never keep content of these)
    if (tag === 'script' || tag === 'style' || tag === 'iframe' || tag === 'object' ||
        tag === 'embed' || tag === 'form' || tag === 'input' || tag === 'meta' || tag === 'link') {
      return '';
    }

    var children = '';
    for (var i = 0; i < node.childNodes.length; i++) children += serialize(node.childNodes[i]);

    if (!ALLOWED_TAGS.hasOwnProperty(tag)) return children; // unwrap unknown tags

    var attrs = '';
    var allowed = ALLOWED_TAGS[tag];
    for (var a = 0; a < node.attributes.length; a++) {
      var attr = node.attributes[a];
      var name = attr.name.toLowerCase();
      if (allowed.indexOf(name) === -1) continue;          // drop onclick, style, class...
      if (name === 'href' && !isSafeUrl(attr.value)) continue;
      attrs += ' ' + name + '="' + String(attr.value).replace(/"/g, '&quot;') + '"';
    }
    if (tag === 'br') return '<br>';
    return '<' + tag + attrs + '>' + children + '</' + tag + '>';
  }

  /** Sanitize pasted HTML: keep safe formatting, drop everything dangerous. */
  function sanitizeHtml(html) {
    if (!html) return '';
    var doc = new DOMParser().parseFromString('<body>' + html + '</body>', 'text/html');
    var out = '';
    for (var i = 0; i < doc.body.childNodes.length; i++) out += serialize(doc.body.childNodes[i]);
    return out.replace(/(<p><\/p>)+$/g, '').trim();
  }

  /** Convert HTML to plain text while preserving lines and paragraphs. */
  var BLOCK_TAGS = { p: 1, div: 1, li: 1, h1: 1, h2: 1, h3: 1, h4: 1, tr: 1, br: 1, pre: 1, blockquote: 1 };

  function plainWalk(node, out) {
    if (node.nodeType === Node.TEXT_NODE) { out.push(node.nodeValue); return; }
    if (node.nodeType !== Node.ELEMENT_NODE) return;
    var tag = node.tagName.toLowerCase();
    if (tag === 'script' || tag === 'style') return;
    if (tag === 'br') { out.push('\n'); return; }
    var block = BLOCK_TAGS.hasOwnProperty(tag);
    for (var i = 0; i < node.childNodes.length; i++) plainWalk(node.childNodes[i], out);
    if (block) out.push('\n');
  }

  function toPlainText(html) {
    if (!html) return '';
    var doc = new DOMParser().parseFromString('<body>' + html + '</body>', 'text/html');
    var out = [];
    for (var i = 0; i < doc.body.childNodes.length; i++) plainWalk(doc.body.childNodes[i], out);
    return out.join('')
      .replace(/\r\n?/g, '\n')
      .replace(/[ \t]+\n/g, '\n')
      .replace(/\n{3,}/g, '\n\n')
      .trim();
  }

  function escapeHtml(s) {
    return escapeText(s).replace(/\n/g, '<br>');
  }

  global.StudyPasteSanitizer = {
    sanitizeHtml: sanitizeHtml,
    toPlainText: toPlainText,
    escapeHtml: escapeHtml,
    isSafeUrl: isSafeUrl
  };
})(typeof window !== 'undefined' ? window : globalThis);
