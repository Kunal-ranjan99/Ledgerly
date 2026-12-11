import { DatabaseSync } from 'node:sqlite';
import { readFileSync, mkdirSync } from 'node:fs';
import { dirname } from 'node:path';
import { randomUUID, randomBytes, scryptSync, timingSafeEqual, createHash } from 'node:crypto';

export const now = () => new Date().toISOString();
export const businessToday = () => new Intl.DateTimeFormat('en-CA',{timeZone:process.env.BUSINESS_TIMEZONE||'Asia/Kolkata',year:'numeric',month:'2-digit',day:'2-digit'}).format(new Date());
export const id = () => randomUUID();
export class AppError extends Error { constructor(message, status = 400) { super(message); this.status = status; } }
export const check = (condition, message, status = 400) => { if (!condition) throw new AppError(message, status); };
export const text = (v, label, max = 160) => { check(typeof v === 'string' && v.trim().length > 0 && v.length <= max, `${label} is required (maximum ${max} characters)`); return v.trim(); };
export const choice = (v, options, label) => { check(options.includes(v), `Invalid ${label}`); return v; };
export const money = (v, zero = false) => { check(Number.isSafeInteger(v) && v >= (zero ? 0 : 1) && v <= 100_000_000_000_000, 'Enter a valid amount with at most two decimal places'); return v; };
export const date = v => { check(typeof v === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(v) && !Number.isNaN(Date.parse(v)) && new Date(v).toISOString().slice(0,10) === v, 'Enter a valid date'); return v; };
export const digest = v => createHash('sha256').update(v).digest('hex');
export function hashPassword(password) {
  check(typeof password === 'string' && password.length >= 12 && password.length <= 128, 'Password must contain 12–128 characters');
  const salt = randomBytes(16).toString('hex');
  return `${salt}:${scryptSync(password, salt, 64).toString('hex')}`;
}
export function verifyPassword(password, stored) {
  if (typeof password !== 'string' || password.length > 128) return false;
  const [salt, hash] = stored.split(':');
  return timingSafeEqual(scryptSync(password, salt, 64), Buffer.from(hash, 'hex'));
}
export const safeUser = u => ({ id:u.id, name:u.name, email:u.email, role:u.role, active:!!u.active, orgs:JSON.parse(u.orgs), version:u.version });

export class Store {
  constructor(path) {
    if (path !== ':memory:') mkdirSync(dirname(path), { recursive:true });
    this.db = new DatabaseSync(path);
    this.db.exec(readFileSync(new URL('./schema.sql', import.meta.url), 'utf8'));
  }
  one(sql, ...args) { return this.db.prepare(sql).get(...args); }
  all(sql, ...args) { return this.db.prepare(sql).all(...args); }
  run(sql, ...args) { return this.db.prepare(sql).run(...args); }
  atomic(fn, preview=false) {
    const depth=this.transactionDepth||0, name=`nested_${depth}`; this.transactionDepth=depth+1;
    this.db.exec(depth?`SAVEPOINT ${name}`:'BEGIN IMMEDIATE');
    try { const value=fn(); if(preview) this.db.exec(depth?`ROLLBACK TO ${name}`:'ROLLBACK'); if(depth)this.db.exec(`RELEASE ${name}`);else if(!preview)this.db.exec('COMMIT'); return value; }
    catch(e) { this.db.exec(depth?`ROLLBACK TO ${name}`:'ROLLBACK'); if(depth)this.db.exec(`RELEASE ${name}`); throw e; }
    finally { this.transactionDepth=depth; }
  }
  audit(u, action, entity, entityId, org, before, after, reason='') {
    this.run('INSERT INTO audit(user_id,action,entity,entity_id,org_id,before_json,after_json,reason,created_at) VALUES(?,?,?,?,?,?,?,?,?)', u?.id ?? null, action, entity, entityId, org ?? null, before ? JSON.stringify(before):null, after ? JSON.stringify(after):null, reason, now());
  }
  scope(u, org) {
    check(this.one('SELECT id FROM organisations WHERE id=?', org), 'Organisation not found',404);
    check(u.role === 'owner' || JSON.parse(u.orgs).includes(org), 'No access to this organisation',403);
  }
  writer(u) { check(['owner','admin','accountant'].includes(u.role),'Your role has read-only access',403); }
  admin(u) { check(['owner','admin'].includes(u.role),'Administrator access required',403); }
  related(table, key, org, required=false) {
    if (!key) { check(!required, `Select ${table.replace(/s$/, '')}`); return null; }
    const row = this.one(`SELECT * FROM ${table} WHERE id=? AND org_id=?`,key,org);
    check(row, `Invalid ${table.replace(/s$/, '')} for this organisation`); return row;
  }
  createOwner(name,email,password) {
    check(!this.one('SELECT id FROM users LIMIT 1'),'An owner already exists');
    const userId=id(); this.run('INSERT INTO users(id,name,email,password,role,created_at) VALUES(?,?,?,?,?,?)',userId,text(name,'Name'),text(email,'Email').toLowerCase(),hashPassword(password),'owner',now());
    const u=this.one('SELECT * FROM users WHERE id=?',userId); this.audit(u,'create','user',userId,null,null,safeUser(u)); return u;
  }
  saveUser(u,b,key=null) {
    this.admin(u);
    return this.atomic(()=>{
      const old=key ? this.one('SELECT * FROM users WHERE id=?',key):null;
      if (key) { check(old,'User not found',404); check(old.version===b.version,'This user changed. Refresh and try again.',409); }
      const role=choice(b.role,['owner','admin','accountant','viewer'],'role');
      check(u.role==='owner' || (role!=='owner' && old?.role!=='owner'),'Only owners can manage owner accounts',403);
      check(typeof b.active==='boolean','Choose active or inactive');
      check(Array.isArray(b.orgs),'Select organisation access');
      for (const org of b.orgs) this.scope(u,org);
      if (u.role !== 'owner' && old) for (const org of JSON.parse(old.orgs)) this.scope(u,org);
      if (old?.role==='owner' && old.active && (!b.active || role!=='owner')) check(this.one("SELECT COUNT(*) n FROM users WHERE role='owner' AND active=1").n>1,'The last active owner cannot be deactivated or demoted');
      const name=text(b.name,'Name'), email=text(b.email,'Email').toLowerCase();
      check(/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email),'Enter a valid email');
      check(!this.one('SELECT id FROM users WHERE email=? AND id<>?',email,key ?? ''),'Email is already in use');
      const password=b.password ? hashPassword(b.password):old?.password;
      check(password,'A password is required');
      const uid=key || id(), orgs=JSON.stringify([...new Set(b.orgs)]);
      if (old) {
        this.run('UPDATE users SET name=?,email=?,password=?,role=?,active=?,orgs=?,version=version+1 WHERE id=?',name,email,password,role,b.active?1:0,orgs,uid);
        this.run('DELETE FROM sessions WHERE user_id=?',uid);
      } else this.run('INSERT INTO users(id,name,email,password,role,active,orgs,created_at) VALUES(?,?,?,?,?,?,?,?)',uid,name,email,password,role,b.active?1:0,orgs,now());
      const result=safeUser(this.one('SELECT * FROM users WHERE id=?',uid));
      this.audit(u,old?'update':'create','user',uid,null,old?safeUser(old):null,result,old?text(b.reason,'Reason',500):''); return result;
    });
  }
  saveMaster(u,table,b,key=null) {
    this.writer(u); choice(table,['organisations','projects','parties','accounts'],'record type');
    if(table==='organisations') check(u.role==='owner','Only owners can manage organisations',403); else this.scope(u,b.org_id);
    return this.atomic(()=>{
      const old=key?this.one(`SELECT * FROM ${table} WHERE id=?`,key):null;
      if(key) { check(old,'Record not found',404); check(old.version===b.version,'This record changed. Refresh and try again.',409); if(table!=='organisations') check(old.org_id===b.org_id,'Organisation cannot be changed'); }
      const values={ name:text(b.name,'Name') };
      if(table!=='organisations') values.org_id=b.org_id;
      if(table==='projects') { values.location=(b.location||'').slice(0,160); values.budget=money(b.budget||0,true); }
      if(table==='parties') { values.kind=choice(b.kind,['customer','supplier','lender','other'],'party type'); values.contact=(b.contact||'').slice(0,160); }
      if(table==='accounts') values.kind=choice(b.kind,['bank','cash'],'account type');
      const uid=key||id();
      if(old) this.run(`UPDATE ${table} SET ${Object.keys(values).map(k=>`${k}=?`).join(',')},version=version+1 WHERE id=?`,...Object.values(values),uid);
      else this.run(`INSERT INTO ${table}(id,${Object.keys(values).join(',')}) VALUES(${Array(Object.keys(values).length+1).fill('?').join(',')})`,uid,...Object.values(values));
      const result=this.one(`SELECT * FROM ${table} WHERE id=?`,uid);
      this.audit(u,old?'update':'create',table,uid,table==='organisations'?uid:b.org_id,old,result,old?text(b.reason,'Reason',500):''); return result;
    });
  }
  loan(u,b) {
    this.writer(u); this.scope(u,b.org_id);
    this.related('parties',b.party_id,b.org_id,true); this.related('projects',b.project_id,b.org_id);
    return this.atomic(()=>{
      const uid=id(); date(b.start_date); if(b.due_date) { date(b.due_date); check(b.due_date>=b.start_date,'Due date cannot precede start date'); }
      this.run('INSERT INTO loans(id,org_id,project_id,party_id,name,start_date,due_date) VALUES(?,?,?,?,?,?,?)',uid,b.org_id,b.project_id||null,b.party_id,text(b.name,'Loan name'),b.start_date,b.due_date||null);
      this.terms(u,uid,{...b,effective_date:b.start_date,reason:'Initial terms'},false);
      const row=this.one('SELECT * FROM loans WHERE id=?',uid); this.audit(u,'create','loans',uid,b.org_id,null,row); return row;
    });
  }
  terms(u,key,b,transaction=true) {
    this.writer(u); const loan=this.one('SELECT * FROM loans WHERE id=?',key); check(loan,'Loan not found',404); this.scope(u,loan.org_id);
    const fn=()=>{
      date(b.effective_date); check(b.effective_date>=loan.start_date,'Terms cannot precede loan start');
      const method=choice(b.method,['none','flat','reducing','compound'],'interest method');
      check(typeof b.rate==='string' && /^\d{1,3}(\.\d{1,4})?$/.test(b.rate) && +b.rate<=100,'Rate must be between 0 and 100');
      check(method!=='none' || +b.rate===0,'Interest-free loans must have zero rate');
      const latest=this.one('SELECT MAX(effective_date) d FROM loan_terms WHERE loan_id=?',key)?.d;
      if(latest) check(b.effective_date>latest,'New terms must take effect after the latest terms');
      const term={id:id(),loan_id:key,effective_date:b.effective_date,method,rate:b.rate,period:choice(b.period,['monthly','yearly'],'rate period'),compounding:choice(b.compounding,['monthly','yearly'],'compounding frequency'),schedule:choice(b.schedule,['monthly','quarterly','yearly','on_demand','custom'],'repayment schedule'),reason:text(b.reason,'Reason',500),created_by:u.id,created_at:now()};
      this.run(`INSERT INTO loan_terms(${Object.keys(term).join(',')}) VALUES(${Object.keys(term).map(()=>'?').join(',')})`,...Object.values(term));
      this.audit(u,'terms','loans',key,loan.org_id,null,term,term.reason); return term;
    }; return transaction?this.atomic(fn):fn();
  }
  balance(org,code,asof='9999-12-31',filters={}) {
    let sql='SELECT COALESCE(SUM(l.amount),0) n FROM lines l JOIN entries e ON e.id=l.entry_id WHERE e.org_id=? AND l.code=? AND e.date<=?'; const args=[org,code,asof];
    for(const [k,v] of Object.entries(filters)) { check(['party_id','loan_id','project_id','account_id'].includes(k),'Invalid filter'); sql+=` AND ${k==='account_id'?'l':'e'}.${k}=?`; args.push(v); }
    return this.one(sql,...args).n;
  }
  post(u,b,preview=false) {
    this.writer(u); this.scope(u,b.org_id);
    return this.atomic(()=>{
      const payload=digest(JSON.stringify(b)); const existing=this.one('SELECT * FROM entries WHERE request_key=?',text(b.request_key,'Request key',100));
      if(existing) { check(existing.org_id===b.org_id && existing.payload_hash===payload,'Request key was already used with different data',409); return existing; }
      date(b.date); check(b.date<=businessToday(),'Future-dated transactions are not posted; record them on the payment date');
      const project=this.related('projects',b.project_id,b.org_id);
      this.related('parties',b.party_id,b.org_id);
      const loan=this.related('loans',b.loan_id,b.org_id);
      const kind=choice(b.kind,['opening_cash','opening_loan','opening_receivable','opening_payable','capital','withdrawal','invoice','receipt','advance','apply_advance','expense','bill','pay_bill','drawdown','repayment','transfer'],'transaction type');
      const amount=money(b.amount), principal=money(b.principal||0,true), interest=money(b.interest||0,true), fees=money(b.fees||0,true);
      const cashKinds=['opening_cash','capital','withdrawal','receipt','advance','expense','pay_bill','drawdown','repayment','transfer'];
      this.related('accounts',b.account_id,b.org_id,cashKinds.includes(kind));
      if(kind!=='repayment') check(principal===0&&interest===0&&fees===0,'Principal, interest and fees are only entered for loan repayments');
      if(['opening_loan','drawdown','repayment'].includes(kind)) { check(loan,'Select a loan'); check(b.date>=loan.start_date,'Payment date cannot precede loan start'); check((b.project_id||null)===loan.project_id,'Use the project assigned to this loan'); check(b.party_id===loan.party_id,'Use the lender assigned to this loan'); }
      if(['opening_receivable','opening_payable','invoice','receipt','advance','apply_advance','bill','pay_bill'].includes(kind)) this.related('parties',b.party_id,b.org_id,true);
      if(!['opening_loan','drawdown','repayment'].includes(kind)) check(!b.loan_id,'This transaction type cannot be linked to a loan');
      const lines=[]; const add=(code,n,account=null)=>{ if(n) lines.push({code,amount:n,account_id:account}); };
      const cash=n=>add('cash',n,b.account_id);
      const outstanding=(code)=>-this.balance(b.org_id,code,b.date,{party_id:b.party_id,...(project?{project_id:project.id}:{})});
      switch(kind) {
        case 'opening_cash': case 'capital': cash(amount); add('capital',-amount); break;
        case 'withdrawal': cash(-amount); add('capital',amount); break;
        case 'opening_loan': add('capital',amount); add('loans',-amount); break;
        case 'opening_receivable': add('receivable',amount); add('capital',-amount); break;
        case 'opening_payable': add('capital',amount); add('payable',-amount); break;
        case 'invoice': add('receivable',amount); add('income',-amount); break;
        case 'receipt': check(amount<=-outstanding('receivable'),'Receipt exceeds customer dues for this date/project. Use customer advance for excess money.'); cash(amount); add('receivable',-amount); break;
        case 'advance': cash(amount); add('advances',-amount); break;
        case 'apply_advance': check(amount<=outstanding('advances') && amount<=-outstanding('receivable'),'Advance application exceeds available advance or customer dues'); add('advances',amount); add('receivable',-amount); break;
        case 'expense': cash(-amount); add('expense',amount); break;
        case 'bill': add('expense',amount); add('payable',-amount); break;
        case 'pay_bill': check(amount<=outstanding('payable'),'Payment exceeds supplier dues for this date/project'); cash(-amount); add('payable',amount); break;
        case 'drawdown': cash(amount); add('loans',-amount); break;
        case 'repayment': check(amount===principal+interest+fees,'Payment total must equal principal + interest + fees'); check(principal<=-this.balance(b.org_id,'loans',b.date,{loan_id:loan.id}),'Principal exceeds outstanding loan balance'); cash(-amount); add('loans',principal); add('interest',interest); add('fees',fees); break;
        case 'transfer': this.related('accounts',b.to_account_id,b.org_id,true); check(b.account_id!==b.to_account_id,'Choose two different accounts'); cash(-amount); add('cash',amount,b.to_account_id); break;
      }
      check(lines.reduce((a,l)=>a+l.amount,0)===0,'Journal does not balance');
      const entry={id:id(),org_id:b.org_id,project_id:b.project_id||null,party_id:b.party_id||null,loan_id:b.loan_id||null,kind,date:b.date,amount,principal,interest,fees,account_id:b.account_id||null,to_account_id:kind==='transfer'?b.to_account_id:null,category:(b.category||'').slice(0,100),reference:(b.reference||'').slice(0,160),note:(b.note||'').slice(0,2000),request_key:b.request_key,payload_hash:payload,created_by:u.id,created_at:now()};
      this.run(`INSERT INTO entries(${Object.keys(entry).join(',')}) VALUES(${Object.keys(entry).map(()=>'?').join(',')})`,...Object.values(entry));
      for(const l of lines) this.run('INSERT INTO lines(entry_id,code,account_id,amount) VALUES(?,?,?,?)',entry.id,l.code,l.account_id,l.amount);
      this.validateRunningBalances(b.org_id);
      this.audit(u,'post','entries',entry.id,b.org_id,null,entry); return entry;
    },preview);
  }
  submit(u,b) {
    this.writer(u); this.scope(u,b.org_id);
    return this.atomic(()=>{
      const existing=this.one('SELECT * FROM approvals WHERE request_key=?',text(b.request_key,'Request key',100));
      if(existing) { check(existing.org_id===b.org_id&&existing.payload_hash===digest(JSON.stringify(b)),'Request key was already used with different data',409); return existing; }
      if(u.role!=='accountant') return this.post(u,b);
      // Validate with the real posting engine, then roll the preview back before queuing.
      this.post(u,b,true);
      const proposal={id:id(),org_id:b.org_id,payload:JSON.stringify(b),request_key:b.request_key,payload_hash:digest(JSON.stringify(b)),submitted_by:u.id,submitted_at:now()};
      this.run(`INSERT INTO approvals(${Object.keys(proposal).join(',')}) VALUES(${Object.keys(proposal).map(()=>'?').join(',')})`,...Object.values(proposal));
      this.audit(u,'submit_for_approval','approvals',proposal.id,b.org_id,null,b);
      return {...proposal,status:'pending'};
    });
  }
  review(u,key,b,approve) {
    this.admin(u);
    return this.atomic(()=>{
      const proposal=this.one('SELECT * FROM approvals WHERE id=?',key); check(proposal,'Approval request not found',404);this.scope(u,proposal.org_id);
      check(proposal.status==='pending','This request has already been reviewed. Refresh to see the result.',409);
      check(proposal.submitted_by!==u.id,'A different owner or admin must review your own submission',403);
      const reason=approve?(b.reason||'Reviewed and approved').slice(0,500):text(b.reason,'Rejection reason',500);
      // Balances may have changed while pending, so posting validates everything again.
      const entry=approve?this.post(u,JSON.parse(proposal.payload)):null;
      this.run('UPDATE approvals SET status=?,reviewed_by=?,reviewed_at=?,reason=?,entry_id=? WHERE id=?',approve?'approved':'rejected',u.id,now(),reason,entry?.id||null,key);
      const result=this.one('SELECT * FROM approvals WHERE id=?',key);this.audit(u,approve?'approve':'reject','approvals',key,proposal.org_id,proposal,result,reason);return result;
    });
  }
  validateRunningBalances(org) {
    // Aggregate each business date before checking, so a same-day correction is atomic.
    for(const [code,sign,key] of [['loans',-1,'loan_id'],['receivable',1,'party_id'],['payable',-1,'party_id'],['advances',-1,'party_id']]) {
      const rows=this.all(`SELECT e.${key} entity,COALESCE(e.project_id,'') project,e.date,SUM(l.amount) n FROM lines l JOIN entries e ON e.id=l.entry_id WHERE e.org_id=? AND l.code=? GROUP BY entity,project,e.date ORDER BY e.date`,org,code);
      const balances=new Map(); for(const r of rows) { const key=r.entity+'|'+r.project; const n=(balances.get(key)||0)+r.n*sign; check(n>=0,`This entry would make ${code} negative on ${r.date}. Correct dependent payments first.`); balances.set(key,n); }
    }
  }
  reverse(u,key,b) {
    this.writer(u); const old=this.one('SELECT * FROM entries WHERE id=?',key); check(old,'Transaction not found',404); this.scope(u,old.org_id);
    return this.atomic(()=>{
      check(!old.reverses,'A reversal cannot itself be reversed'); check(!this.one('SELECT id FROM entries WHERE reverses=?',key),'Already reversed',409);
      date(b.date); check(b.date>=old.date && b.date<=businessToday(),'Reversal date must be on or after the original and no later than today');
      const reason=text(b.reason,'Correction reason',500), uid=id();
      const entry={...old,id:uid,kind:'reversal',date:b.date,note:reason,request_key:id(),payload_hash:digest(reason),created_by:u.id,created_at:now(),reverses:key};
      this.run(`INSERT INTO entries(${Object.keys(entry).join(',')}) VALUES(${Object.keys(entry).map(()=>'?').join(',')})`,...Object.values(entry));
      for(const l of this.all('SELECT * FROM lines WHERE entry_id=?',key)) this.run('INSERT INTO lines(entry_id,code,account_id,amount) VALUES(?,?,?,?)',uid,l.code,l.account_id,-l.amount);
      this.validateRunningBalances(old.org_id); this.audit(u,'reverse','entries',uid,old.org_id,old,entry,reason); return entry;
    });
  }
  state(u,org,asof) {
    this.scope(u,org); date(asof);
    const masters={}; for(const t of ['projects','parties','accounts','loans']) masters[t]=this.all(`SELECT * FROM ${t} WHERE org_id=? ORDER BY name`,org);
    const bal=code=>this.balance(org,code,asof);
    const balance={cash:bal('cash'),receivable:bal('receivable'),loans:-bal('loans'),payable:-bal('payable'),advances:-bal('advances'),capital:-bal('capital'),income:-bal('income'),expense:bal('expense'),interest:bal('interest'),fees:bal('fees')};
    balance.profit=balance.income-balance.expense-balance.interest-balance.fees;
    balance.assets=balance.cash+balance.receivable; balance.liabilities=balance.loans+balance.payable+balance.advances; balance.equity=balance.capital+balance.profit;
    balance.check=balance.assets-balance.liabilities-balance.equity;
    for(const k of Object.keys(balance)) if(Object.is(balance[k],-0)) balance[k]=0;
    for(const a of masters.accounts) a.balance=this.balance(org,'cash',asof,{account_id:a.id});
    for(const p of masters.parties) { p.receivable=this.balance(org,'receivable',asof,{party_id:p.id}); p.payable=-this.balance(org,'payable',asof,{party_id:p.id}); p.advances=-this.balance(org,'advances',asof,{party_id:p.id}); }
    for(const l of masters.loans) { l.balance=-this.balance(org,'loans',asof,{loan_id:l.id}); l.terms=this.all('SELECT * FROM loan_terms WHERE loan_id=? ORDER BY effective_date DESC',l.id); l.current_terms=l.terms.find(t=>t.effective_date<=asof) || null; }
    for(const p of masters.projects) { p.income=-this.balance(org,'income',asof,{project_id:p.id}); p.expense=['expense','interest','fees'].reduce((s,c)=>s+this.balance(org,c,asof,{project_id:p.id}),0); p.profit=p.income-p.expense; }
    const entries=this.all('SELECT e.*,u.name actor,p.name party,pr.name project,a.name account,(SELECT id FROM entries r WHERE r.reverses=e.id) reversed_by FROM entries e JOIN users u ON u.id=e.created_by LEFT JOIN parties p ON p.id=e.party_id LEFT JOIN projects pr ON pr.id=e.project_id LEFT JOIN accounts a ON a.id=e.account_id WHERE e.org_id=? AND e.date<=? ORDER BY e.date DESC,e.created_at DESC LIMIT 1000',org,asof);
    const cashflow=this.all("SELECT substr(e.date,1,7) month,SUM(CASE WHEN COALESCE(original.kind,e.kind) IN ('receipt','advance','drawdown','capital') THEN l.amount ELSE 0 END) incoming,SUM(CASE WHEN COALESCE(original.kind,e.kind) IN ('expense','pay_bill','repayment','withdrawal') THEN -l.amount ELSE 0 END) outgoing FROM lines l JOIN entries e ON e.id=l.entry_id LEFT JOIN entries original ON original.id=e.reverses WHERE e.org_id=? AND e.date<=? AND l.code='cash' AND COALESCE(original.kind,e.kind) NOT IN ('transfer','opening_cash') GROUP BY month ORDER BY month DESC LIMIT 6",org,asof).reverse();
    const expenses=this.all("SELECT COALESCE(NULLIF(e.category,''),'Uncategorised') category,SUM(l.amount) amount FROM entries e JOIN lines l ON l.entry_id=e.id WHERE e.org_id=? AND e.date<=? AND l.code IN ('expense','interest','fees') GROUP BY category HAVING SUM(l.amount)<>0 ORDER BY SUM(l.amount) DESC",org,asof);
    const audit=this.all('SELECT a.*,u.name actor FROM audit a LEFT JOIN users u ON u.id=a.user_id WHERE a.org_id=? ORDER BY a.id DESC LIMIT 100',org);
    const organisations=this.all('SELECT * FROM organisations ORDER BY name').filter(o=>u.role==='owner'||JSON.parse(u.orgs).includes(o.id));
    const approvals=u.role==='viewer'?[]:this.all('SELECT a.*,u.name actor,r.name reviewer FROM approvals a JOIN users u ON u.id=a.submitted_by LEFT JOIN users r ON r.id=a.reviewed_by WHERE a.org_id=? ORDER BY a.submitted_at DESC LIMIT 200',org).filter(a=>u.role!=='accountant'||a.submitted_by===u.id);
    return {...masters,balance,entries,cashflow,expenses,audit,approvals,organisations,asof,user:safeUser(u),synced_at:now()};
  }
}
