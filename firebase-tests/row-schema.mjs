// Generate the cloud allowlist from the reviewed Room v1 schema. New schema versions need a deliberate migration.
import { readFileSync, readdirSync, writeFileSync } from 'node:fs';
const schemas = new URL('../core/database/schemas/', import.meta.url);
const db = readdirSync(schemas).find(n => n.includes('wedledger'));
const entities = JSON.parse(readFileSync(new URL(db + '/1.json', schemas))).database.entities;
export const tables = new Map(entities.filter(e => !['templates', 'backups', 'scans'].includes(e.tableName))
  .map(e => [e.tableName, e.fields]));

function generate() {
  const out = ['    // Schema checked by node firebase-tests/row-schema.mjs --check'];
  const names = [...tables.keys()].sort();
  out.push('    function allowedTable(t) {', '      return t in [');
  for (let i = 0; i < names.length; i += 7) {
    out.push('        ' + names.slice(i, i + 7).map(n => "'" + n + "'").join(', ') + (i + 7 < names.length ? ',' : ''));
  }
  out.push('      ];', '    }');
  // Dispatch to one validator. Splitting at the first letter keeps each expression small.
  for (const table of names) {
    const fields = tables.get(table);
    const key = table === 'settings' ? 'name' : 'id';
    out.push('    function row_' + table + '(k, d) {');
    const matchKey = table === 'audit' ? "d.id is int && string(d.id) == k" : "d['" + key + "'] == k";
    out.push('      return d.size() == ' + fields.length + ' && ' + matchKey);
    for (const {columnName: c, affinity, notNull} of fields) {
      if (c === key) continue;
      const type = {TEXT:'string', INTEGER:'int'}[affinity];
      if (!type) throw Error('Unsupported column ' + c);
      const path = "d['" + c + "']";
      let condition = path + ' is ' + type;
      if (type === 'string') condition += ' && ' + path + '.size() <= 65536';
      if (table === 'documents' && c === 'text') condition = path + " == ''";
      out.push('          && ' + (notNull ? condition : '(' + path + ' == null || (' + condition + '))'));
    }
    out[out.length - 1] += ';';
    out.push('    }');
  }
  const prefixes = [...new Set(names.map(n=>n[0]))];
  for (const prefix of prefixes) {
    out.push('    function group_' + prefix + '(t, k, d) {');
    const items = names.filter(n=>n.startsWith(prefix));
    out.push("      return " + items.map(n => "(t == '" + n + "' && row_" + n + "(k, d))").join('\n          || ') + ';');
    out.push('    }');
  }
  out.push('    function validCanonicalData(t, k, d) {');
  out.push("      return " + prefixes.map(p => "(t[0] == '" + p + "' && group_" + p + "(t, k, d))").join('\n          || ') + ';');
  out.push('    }');
  return out.join('\n')+'\n';
}
if (process.argv[1] === new URL(import.meta.url).pathname) {
  const path = new URL('../firestore.rules',import.meta.url);
  const rules = readFileSync(path,'utf8');
  const start = '    // BEGIN GENERATED ROW SCHEMAS\n';
  const end = '    // END GENERATED ROW SCHEMAS';
  if (!rules.includes(start) || !rules.includes(end)) throw Error('Missing Firestore schema markers');
  const expected = rules.slice(0, rules.indexOf(start) + start.length) + generate() + rules.slice(rules.indexOf(end));
  if (process.argv.includes('--check')) {
    if (rules !== expected) throw Error('Run node firebase-tests/row-schema.mjs and review the changes.');
  } else writeFileSync(path, expected);
}
