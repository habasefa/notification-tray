const { defineConfig } = require('eslint/config');
const universe = require('eslint-config-universe/flat/native');

module.exports = defineConfig([
  { ignores: ['build', 'plugin/build', 'example/android'] },
  ...universe,
  // TypeScript checks this, and the rule misses what expo-notifications re-exports.
  { rules: { 'import/namespace': 'off' } },
]);
