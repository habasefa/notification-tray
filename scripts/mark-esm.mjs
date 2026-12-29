// The build is made of ES modules. Node.js only knows that from a package.json, and the one
// of the package cannot say so because Expo loads app.plugin.js as CommonJS.
import { writeFileSync } from 'node:fs';

writeFileSync(new URL('../build/package.json', import.meta.url), '{ "type": "module" }\n');
