/*
 * The page side of the JavaScript console in Developer options. background.js adds it to pages only
 * while developer options are on. It copies what a page writes to its console, and the errors it
 * does not catch, and runs what the user types. arc_page.js carries the messages to the app.
 */
(() => {
  "use strict";
  if (window.top !== window) return;
  if (globalThis.shiiraConsole) {
    globalThis.shiiraConsole.set(true);
    return;
  }

  const MAX_TEXT = 4000;
  const MAX_WAITING = 200;
  const LEVELS = { log: "log", info: "log", debug: "log", dir: "log", table: "log", trace: "log", warn: "warn", error: "error" };
  const page = window.wrappedJSObject;
  let on = true;
  let busy = false;
  let waiting = [];
  let skipped = 0;
  let timer = 0;

  // ---------- Text ----------

  function kindOf(value) {
    return Object.prototype.toString.call(value).slice(8, -1);
  }

  function describe(value, depth) {
    if (value === null) return "null";
    const type = typeof value;
    if (type === "string") return depth ? JSON.stringify(value.slice(0, MAX_TEXT)) : value.slice(0, MAX_TEXT);
    if (type === "bigint") return value + "n";
    if (type === "function") return "function " + (value.name || "(anonymous)");
    if (type !== "object") return String(value);
    try {
      if (typeof value.nodeType === "number" && typeof value.nodeName === "string") {
        return value.nodeType === 1
          ? "<" + value.localName + (value.id ? ' id="' + value.id + '"' : "") + ">"
          : value.nodeName;
      }
      const kind = kindOf(value);
      if (kind === "Error" || kind === "DOMException") return String(value.name) + ": " + String(value.message);
      if (kind === "Date") return isNaN(value) ? "Invalid Date" : value.toISOString();
      if (kind === "RegExp") return String(value);
      const isList = Array.isArray(value);
      if (!isList && kind !== "Object") return "[" + kind + "]";
      if (depth >= 3) return isList ? "[…]" : "{…}";
      const keys = Object.keys(value);
      const parts = keys.slice(0, 30).map((key) => {
        const text = describe(value[key], depth + 1);
        return isList ? text : key + ": " + text;
      });
      if (keys.length > 30) parts.push("…");
      return isList ? "[" + parts.join(", ") + "]" : "{" + parts.join(", ") + "}";
    } catch (_) {
      return "[object]";
    }
  }

  function textOf(args) {
    const rest = Array.from(args);
    let first = "";
    if (rest.length > 1 && typeof rest[0] === "string" && rest[0].includes("%")) {
      first = rest.shift().replace(/%([sdifoOc%])/g, (whole, letter) => {
        if (letter === "%") return "%";
        if (!rest.length) return whole;
        const value = rest.shift();
        if (letter === "c") return "";
        if (letter === "d" || letter === "i") return String(parseInt(value, 10));
        if (letter === "f") return String(parseFloat(value));
        return describe(value, 0);
      });
      return [first].concat(rest.map((value) => describe(value, 0))).join(" ").slice(0, MAX_TEXT);
    }
    return rest.map((value) => describe(value, 0)).join(" ").slice(0, MAX_TEXT);
  }

  /** The first place in the call that is not in this file. */
  function caller() {
    for (const line of String(new Error().stack || "").split("\n")) {
      const found = /@(.*?):(\d+):\d+$/.exec(line);
      if (found && !found[1].startsWith("moz-extension:")) return { source: found[1], line: Number(found[2]) };
    }
    return { source: "", line: 0 };
  }

  // ---------- Sending ----------

  function flush() {
    timer = 0;
    const send = globalThis.shiiraPagePost;
    if (!waiting.length || typeof send !== "function") return;
    const entries = skipped ? [{ level: "warn", text: skipped + " messages skipped", source: "", line: 0 }].concat(waiting) : waiting;
    if (!send({ type: "console", entries: entries })) return;
    waiting = [];
    skipped = 0;
  }

  // In groups, so a page that writes in a loop cannot flood the app.
  function add(level, text, place) {
    waiting.push({ level: level, text: text, source: String(place.source || "").slice(0, 500), line: place.line || 0 });
    if (waiting.length > MAX_WAITING) {
      waiting.shift();
      skipped++;
    }
    if (!timer) timer = setTimeout(flush, 150);
  }

  function record(level, args) {
    if (!on || busy) return;
    busy = true;
    try {
      add(level, textOf(args), caller());
    } catch (_) {
    } finally {
      busy = false;
    }
  }

  // ---------- What the page writes ----------

  function copyCalls(name, level, wanted) {
    const target = page.console;
    const original = target && target[name];
    if (typeof original !== "function") return;
    target[name] = exportFunction(function (...args) {
      if (!wanted || wanted(args)) record(level, wanted ? ["Assertion failed:"].concat(args.slice(1)) : args);
      return Reflect.apply(original, target, args);
    }, page);
  }

  for (const name of Object.keys(LEVELS)) copyCalls(name, LEVELS[name]);
  copyCalls("assert", "error", (args) => !args[0]);

  window.addEventListener("error", (event) => {
    if (on && event.message) add("error", String(event.message).slice(0, MAX_TEXT), { source: event.filename, line: event.lineno });
  });
  window.addEventListener("unhandledrejection", (event) => {
    if (on) add("error", ("Uncaught (in promise) " + describe(event.reason, 0)).slice(0, MAX_TEXT), { source: "", line: 0 });
  });

  // ---------- What the user types ----------

  function run(code) {
    if (!on) return;
    let level = "log";
    let text;
    try {
      // This is the page's own eval, so the code gets what the page has and nothing of the app's.
      text = "< " + describe(window.eval(String(code)), 1);
    } catch (error) {
      level = "error";
      text = describe(error, 0);
    }
    add(level, text.slice(0, MAX_TEXT), { source: "", line: 0 });
  }

  globalThis.shiiraConsole = {
    set(next) {
      on = next;
      if (on) flush();
      else {
        waiting = [];
        skipped = 0;
      }
    },
    run: run
  };
  flush();
})();
