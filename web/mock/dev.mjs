// Sobe a API simulada e o ng serve da face pedida no mesmo processo (Ctrl+C encerra os dois).
// Uso: node mock/dev.mjs service-manager | smart-cloud
import { spawn } from 'node:child_process';
import './api-simulada.mjs';

const app = process.argv[2];
if (!['service-manager', 'smart-cloud'].includes(app)) {
  console.error('Uso: node mock/dev.mjs service-manager | smart-cloud');
  process.exit(1);
}
const ng = spawn('npx', ['ng', 'serve', app, '--proxy-config', `mock/proxy.${app}.json`], { stdio: 'inherit' });
ng.on('exit', (codigo) => process.exit(codigo ?? 0));
