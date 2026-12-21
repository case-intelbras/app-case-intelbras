(() => {
  const script = document.currentScript;
  const root = new URL("../../", script.src);
  const render = async () => {
    if (window.mermaid) {
      window.mermaid.initialize({ startOnLoad: false, securityLevel: "strict", theme: "neutral" });
      const diagrams = document.querySelectorAll(".service-diagram:not([data-processed])");
      diagrams.forEach(node => { node.textContent = node.textContent; });
      await window.mermaid.run({ nodes: diagrams });
    }
    const reference = document.getElementById("api-reference");
    if (reference && !reference.dataset.loaded && window.SwaggerUIBundle) {
      reference.dataset.loaded = "true";
      window.SwaggerUIBundle({
        url: new URL("assets/openapi.json", root).href,
        dom_id: "#api-reference",
        deepLinking: false,
        filter: true,
        docExpansion: "list",
        supportedSubmitMethods: [],
        validatorUrl: null,
        presets: [window.SwaggerUIBundle.presets.apis]
      });
    }
  };
  if (typeof document$ !== "undefined") {
    document$.subscribe(() => render().catch(console.error));
  } else {
    document.addEventListener("DOMContentLoaded", () => render().catch(console.error));
  }
})();
