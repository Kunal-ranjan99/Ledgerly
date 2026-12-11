import http from 'node:http';
import { readFileSync, existsSync, mkdirSync, writeFileSync, unlinkSync } from 'node:fs';
import { resolve, dirname, extname } from 'node:path';
import { fileURLToPath } from 'node:url';
import { randomBytes } from 'node:crypto';
import { Store, AppError, check, text, digest, now, id, verifyPassword, hashPassword, safeUser, businessToday } from './store.mjs';

const root=resolve(dirname(fileURLToPath(import.meta.url)),'..');
const dummyPassword=hashPassword(randomBytes(24).toString('hex'));
export function createApp({database=resolve(root,'data/ledgerly.db'),production=false,origin='',uploadDir=resolve(root,'data/attachments')}={}) {
  const store=new Store(database), attempts=new Map();
  store.db.exec('CREATE TABLE IF NOT EXISTS attachments(id TEXT PRIMARY KEY,entry_id TEXT NOT NULL REFERENCES entries(id),name TEXT NOT NULL,mime TEXT NOT NULL,size INTEGER NOT NULL,created_by TEXT NOT NULL REFERENCES users(id),created_at TEXT NOT NULL)');
  function json(res,status,data,headers={}) { res.writeHead(status,{'Content-Type':'application/json; charset=utf-8',...headers}); res.end(JSON.stringify(data)); }
  async function body(req) {
    check((req.headers['content-type']||'').startsWith('application/json'),'JSON body required',415);
    const chunks=[]; let size=0; for await(const chunk of req) { size+=chunk.length; check(size<=7_500_000,'Request is too large',413); chunks.push(chunk); }
    try { const b=JSON.parse(Buffer.concat(chunks).toString()); check(b && typeof b==='object'&&!Array.isArray(b),'Object body required'); return b; } catch(e) { if(e instanceof AppError) throw e; throw new AppError('Invalid JSON body'); }
  }
  function session(req) {
    const token=(req.headers.cookie||'').split(';').map(s=>s.trim()).find(s=>s.startsWith('ledgerly='))?.slice(9);
    check(token,'Please sign in',401);
    const s=store.one('SELECT * FROM sessions WHERE id=? AND expires>?',digest(token),Date.now()); check(s,'Session expired. Please sign in again.',401);
    const u=store.one('SELECT * FROM users WHERE id=? AND active=1',s.user_id); check(u,'This account is inactive',401); return {s,u};
  }
  const cookie=(token,age)=>`ledgerly=${token}; HttpOnly; SameSite=Strict; Path=/; Max-Age=${age}${production?'; Secure':''}`;
  const server=http.createServer(async(req,res)=>{
    res.setHeader('X-Content-Type-Options','nosniff'); res.setHeader('X-Frame-Options','DENY'); res.setHeader('Referrer-Policy','no-referrer');
    res.setHeader('Content-Security-Policy',"default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'; font-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'");
    res.setHeader('Cache-Control','no-store');
    if(production) res.setHeader('Strict-Transport-Security','max-age=31536000');
    try {
      const url=new URL(req.url,'http://localhost'), path=url.pathname, method=req.method;
      if(method!=='GET' && method!=='HEAD') {
        const expected=origin || `http://${req.headers.host}`;
        check(!production || !!origin,'Server origin is not configured',503);
        check(!req.headers.origin || req.headers.origin===expected,'Request origin is not allowed',403);
        check(req.headers['sec-fetch-site']!=='cross-site','Cross-site requests are not allowed',403);
      }
      if(path==='/health') return json(res,200,{status:'ok'});
      if(path==='/api/login' && method==='POST') {
        const b=await body(req), email=String(b.email||'').trim().toLowerCase();
        const ip=req.socket.remoteAddress||'local'; const keys=[`ip:${ip}`,`email:${email}`];
        for(const key of keys) { const a=attempts.get(key); check(!a || a.until<Date.now() || a.count<10,'Too many attempts. Please try again in 15 minutes.',429); }
        const u=store.one('SELECT * FROM users WHERE email=?',email);
        const valid=verifyPassword(b.password,u?.password||dummyPassword);
        if(!u || !u.active || !valid) {
          for(const key of keys) { const a=attempts.get(key); attempts.set(key,{count:(a&&a.until>Date.now()?a.count:0)+1,until:Date.now()+900000}); }
          if(attempts.size>10000) for(const [key,v] of attempts) if(v.until<Date.now()) attempts.delete(key);
          throw new AppError('Email or password is incorrect',401);
        }
        attempts.delete(`email:${email}`);
        const token=randomBytes(32).toString('hex'),csrf=randomBytes(24).toString('hex');
        store.run('DELETE FROM sessions WHERE expires<?',Date.now()); store.run('INSERT INTO sessions(id,user_id,csrf,expires) VALUES(?,?,?,?)',digest(token),u.id,csrf,Date.now()+12*3600000);
        store.audit(u,'login','user',u.id,null,null,null);
        return json(res,200,{user:safeUser(u),csrf},{'Set-Cookie':cookie(token,12*3600)});
      }
      if(path.startsWith('/api/')) {
        const {s,u}=session(req);
        if(!['GET','HEAD'].includes(method)) check(req.headers['x-csrf-token']===s.csrf,'Please refresh before submitting',403);
        if(path==='/api/session' && method==='GET') return json(res,200,{user:safeUser(u),csrf:s.csrf,organisations:store.all('SELECT * FROM organisations ORDER BY name').filter(o=>u.role==='owner'||JSON.parse(u.orgs).includes(o.id))});
        if(path==='/api/logout' && method==='POST') { store.run('DELETE FROM sessions WHERE id=?',s.id); return json(res,200,{ok:true},{'Set-Cookie':cookie('',0)}); }
        if(path==='/api/password' && method==='POST') {
          const b=await body(req); check(verifyPassword(b.current,u.password),'Current password is incorrect');
          store.atomic(()=>{store.run('UPDATE users SET password=?,version=version+1 WHERE id=?',hashPassword(b.password),u.id); store.run('DELETE FROM sessions WHERE user_id=?',u.id); store.audit(u,'password_change','user',u.id,null,null,null);});
          return json(res,200,{ok:true},{'Set-Cookie':cookie('',0)});
        }
        if(path==='/api/state' && method==='GET') return json(res,200,store.state(u,url.searchParams.get('org'),url.searchParams.get('asof')||businessToday()));
        if(path==='/api/users' && method==='GET') { store.admin(u); return json(res,200,store.all('SELECT * FROM users ORDER BY name').filter(x=>u.role==='owner'||(x.role!=='owner' && JSON.parse(x.orgs).every(o=>JSON.parse(u.orgs).includes(o)))).map(safeUser)); }
        if(path==='/api/admin-audit' && method==='GET') { check(u.role==='owner','Owner access required',403); return json(res,200,store.all('SELECT a.*,u.name actor FROM audit a LEFT JOIN users u ON u.id=a.user_id WHERE a.org_id IS NULL ORDER BY a.id DESC LIMIT 200')); }
        if(/^\/api\/users(?:\/[^/]+)?$/.test(path) && ['POST','PUT'].includes(method)) return json(res,200,store.saveUser(u,await body(req),path.split('/')[3]||null));
        const master=path.match(/^\/api\/(organisations|projects|parties|accounts)(?:\/([^/]+))?$/);
        if(master && ['POST','PUT'].includes(method)) return json(res,200,store.saveMaster(u,master[1],await body(req),master[2]||null));
        if(path==='/api/loans' && method==='POST') return json(res,201,store.loan(u,await body(req)));
        const term=path.match(/^\/api\/loans\/([^/]+)\/terms$/);
        if(term && method==='POST') return json(res,201,store.terms(u,term[1],await body(req)));
        if(path==='/api/entries' && method==='POST') return json(res,201,store.submit(u,await body(req)));
        const review=path.match(/^\/api\/approvals\/([^/]+)\/(approve|reject)$/);
        if(review && method==='POST') return json(res,200,store.review(u,review[1],await body(req),review[2]==='approve'));
        const reverse=path.match(/^\/api\/entries\/([^/]+)\/reverse$/);
        if(reverse && method==='POST') { store.admin(u); return json(res,201,store.reverse(u,reverse[1],await body(req))); }
        const attachment=path.match(/^\/api\/entries\/([^/]+)\/attachments$/);
        if(attachment) {
          const entry=store.one('SELECT * FROM entries WHERE id=?',attachment[1]); check(entry,'Transaction not found',404); store.scope(u,entry.org_id);
          if(method==='GET') return json(res,200,store.all('SELECT * FROM attachments WHERE entry_id=?',entry.id));
          if(method==='POST') {
            store.writer(u); const b=await body(req),name=text(b.name,'File name',200); check(typeof b.data==='string' && /^[A-Za-z0-9+/]*={0,2}$/.test(b.data),'Invalid attachment');
            const bytes=Buffer.from(b.data,'base64'); check(bytes.length>0 && bytes.length<=5*1024*1024,'Attachments must be under 5 MB');
            let mime=''; if(bytes.subarray(0,5).toString()==='%PDF-') mime='application/pdf'; else if(bytes.subarray(0,8).equals(Buffer.from([137,80,78,71,13,10,26,10]))) mime='image/png'; else if(bytes[0]===255&&bytes[1]===216&&bytes[2]===255) mime='image/jpeg';
            check(mime,'Only PDF, PNG and JPEG attachments are supported'); check(store.one('SELECT COUNT(*) n FROM attachments WHERE entry_id=?',entry.id).n<10,'Maximum 10 attachments per transaction');
            const uid=id(); mkdirSync(uploadDir,{recursive:true}); const target=resolve(uploadDir,uid); writeFileSync(target,bytes,{flag:'wx'});
            try { store.atomic(()=>{store.run('INSERT INTO attachments VALUES(?,?,?,?,?,?,?)',uid,entry.id,name,mime,bytes.length,u.id,now()); store.audit(u,'attach','entries',entry.id,entry.org_id,null,{id:uid,name,size:bytes.length});}); } catch(e) { unlinkSync(target); throw e; }
            return json(res,201,{id:uid,name});
          }
        }
        const file=path.match(/^\/api\/attachments\/([^/]+)$/);
        if(file && method==='GET') {
          const a=store.one('SELECT a.*,e.org_id FROM attachments a JOIN entries e ON e.id=a.entry_id WHERE a.id=?',file[1]); check(a,'Attachment not found',404); store.scope(u,a.org_id);
          res.writeHead(200,{'Content-Type':a.mime,'Content-Disposition':`attachment; filename*=UTF-8''${encodeURIComponent(a.name)}`}); return res.end(readFileSync(resolve(uploadDir,a.id)));
        }
        if(path==='/api/export' && method==='GET') {
          const org=url.searchParams.get('org'); store.scope(u,org); const rows=store.all('SELECT e.date,e.kind,p.name customer,pr.name project,e.amount,e.principal,e.interest,e.fees,e.category,e.reference,e.note,u.name entered_by,e.created_at,e.reverses FROM entries e LEFT JOIN parties p ON p.id=e.party_id LEFT JOIN projects pr ON pr.id=e.project_id JOIN users u ON u.id=e.created_by WHERE e.org_id=? ORDER BY e.date,e.created_at',org);
          const cols=['date','kind','customer','project','amount','principal','interest','fees','category','reference','note','entered_by','created_at','reverses'];
          const escape=v=>`"${String(v??'').replace(/^[=+@\-\t\r]/,"'$&").replaceAll('"','""')}"`;
          const csv=[cols.join(','),...rows.map(r=>cols.map(k=>escape(['amount','principal','interest','fees'].includes(k)?(r[k]/100).toFixed(2):r[k])).join(','))].join('\r\n');
          res.writeHead(200,{'Content-Type':'text/csv; charset=utf-8','Content-Disposition':'attachment; filename="ledgerly-transactions.csv"'}); return res.end('\uFEFF'+csv);
        }
        throw new AppError('Endpoint not found',404);
      }
      check(['GET','HEAD'].includes(method),'Method not allowed',405);
      const staticFiles={'/':'index.html','/index.html':'index.html','/app.js':'app.js','/styles.css':'styles.css','/icon.svg':'icon.svg','/manifest.json':'manifest.json'};
      const name=staticFiles[path]; check(name,'Page not found',404); const target=resolve(root,'public',name); check(existsSync(target),'App assets not installed',503);
      const type={'.html':'text/html','.js':'text/javascript','.css':'text/css','.svg':'image/svg+xml','.json':'application/json'}[extname(name)]; res.writeHead(200,{'Content-Type':type+'; charset=utf-8'}); res.end(method==='HEAD'?undefined:readFileSync(target));
    } catch(e) { const status=e instanceof AppError?e.status:500; if(status===500) console.error('Request failed:',e.message); json(res,status,{error:status===500?'Server error. Your changes were not confirmed. Please retry.':e.message}); }
  });
  server.requestTimeout=30000; server.headersTimeout=10000; server.keepAliveTimeout=5000;
  return {server,store};
}
if(process.argv[1] && resolve(process.argv[1])===fileURLToPath(import.meta.url)) {
  const {server}=createApp({database:process.env.DB_PATH||resolve(root,'data/ledgerly.db'),production:process.env.NODE_ENV==='production',origin:process.env.APP_ORIGIN||'',uploadDir:process.env.UPLOAD_DIR||resolve(root,'data/attachments')});
  const port=Number(process.env.PORT||8787),host=process.env.HOST||'127.0.0.1'; server.listen(port,host,()=>console.log(`Ledgerly listening at http://${host}:${port}`));
  for(const signal of ['SIGTERM','SIGINT']) process.on(signal,()=>server.close(()=>process.exit(0)));
}
