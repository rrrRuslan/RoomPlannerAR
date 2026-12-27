// Prints glTF-Validator errors (severity 0) of one GLB, one per line.
const fs = require('node:fs');
const validator = require('gltf-validator');

validator
  .validateBytes(new Uint8Array(fs.readFileSync(process.argv[2])), { maxIssues: 0 })
  .then((report) => {
    for (const m of report.issues.messages.filter((m) => m.severity === 0)) {
      console.log(`${m.code} ${m.pointer}: ${m.message}`);
    }
  })
  .catch((error) => console.log(String(error)));
