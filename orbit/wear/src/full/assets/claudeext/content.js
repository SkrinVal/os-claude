// Orbit: nimmt diktierten Text von der Uhr entgegen und meldet, wenn Claude fertig geschrieben hat.
// Es wird nur auf Tippen des Nutzers etwas eingefügt oder gesendet.
(function () {
  let port;
  try { port = browser.runtime.connectNative("orbit"); } catch (e) { return; }

  function editor() {
    return document.querySelector('div[contenteditable="true"]') || document.querySelector("textarea");
  }

  function insert(text) {
    const e = editor();
    if (!e) { port.postMessage({ type: "noinput" }); return; }
    e.focus();
    if (e.tagName === "TEXTAREA") {
      const set = Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, "value").set;
      set.call(e, (e.value ? e.value + " " : "") + text);
      e.dispatchEvent(new Event("input", { bubbles: true }));
    } else {
      document.execCommand("insertText", false, text);
    }
    port.postMessage({ type: "inserted" });
  }

  function send() {
    const e = editor();
    const b = document.querySelector('button[aria-label*="send" i], button[aria-label*="senden" i]');
    if (b && !b.disabled) { b.click(); }
    else if (e) {
      e.focus();
      e.dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", code: "Enter", keyCode: 13, which: 13, bubbles: true, cancelable: true }));
    }
    port.postMessage({ type: "sent" });
  }

  port.onMessage.addListener(function (m) {
    if (!m) return;
    if (m.type === "insert") insert(m.text || "");
    if (m.type === "send") send();
  });

  // Fertig-Erkennung: Solange Claude schreibt, gibt es einen Stopp-Knopf. Verschwindet er, ist die Antwort da.
  let busy = false, queued = false;
  function check() {
    queued = false;
    const s = !!document.querySelector('button[aria-label*="stop" i]');
    if (busy && !s) port.postMessage({ type: "done" });
    busy = s;
  }
  new MutationObserver(function () {
    if (!queued) { queued = true; setTimeout(check, 400); }
  }).observe(document.documentElement, { childList: true, subtree: true });
})();
