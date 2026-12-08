// Sobe a API simulada e o ng serve da face pedida no mesmo processo (Ctrl+C encerra os dois).
// Uso: node mock/dev.mjs service-manager | smart-cloud
import { spawn } from 'node:child_process';
import './api-simulada.mjs';

const app = process.argv[2];
if (!['service-manager', 'smart-cloud'].includes(app)) {
  console.error('Uso: node mock/dev.mjs service-manager | smart-cloud');
  process.exit(1);
}
// Sass em JavaScript puro em vez do binário do sass-embedded, que exige macOS 14 ou mais novo
// ("VM initialization failed: Current Mac OS X version 12.0 is lower than minimum supported version 14.0").
// Compila um pouco mais devagar e funciona em qualquer sistema.
const env = { ...process.env, NG_BUILD_SASS_EMBEDDED: process.env.NG_BUILD_SASS_EMBEDDED ?? '0' };
const ng = spawn('npx', ['ng', 'serve', app, '--proxy-config', `mock/proxy.${app}.json`], { stdio: 'inherit', env });
ng.on('exit', (codigo) => process.exit(codigo ?? 0));
