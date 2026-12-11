import { Store } from './store.mjs';
import { resolve } from 'node:path';
import { randomUUID } from 'node:crypto';
const db=new Store(process.env.DB_PATH||resolve('data/ledgerly.db'));
const user=db.createOwner(process.env.OWNER_NAME||'Owner',process.env.OWNER_EMAIL||'owner@example.com',process.env.OWNER_PASSWORD||'');
const org=db.saveMaster(user,'organisations',{name:process.env.ORG_NAME||'My organisation'});
const bank=db.saveMaster(user,'accounts',{org_id:org.id,name:'Primary bank account',kind:'bank'});
db.saveMaster(user,'accounts',{org_id:org.id,name:'Cash in hand',kind:'cash'});
if(process.env.SEED_DEMO==='1') {
  const project=db.saveMaster(user,'projects',{org_id:org.id,name:'Riverside Residences',location:'Mumbai',budget:250000000});
  const second=db.saveMaster(user,'projects',{org_id:org.id,name:'Solar Park',location:'Nanded',budget:180000000});
  const customer=db.saveMaster(user,'parties',{org_id:org.id,name:'Northstar Developers',kind:'customer',contact:'Demo customer'});
  const lender=db.saveMaster(user,'parties',{org_id:org.id,name:'Summit Finance',kind:'lender',contact:'Demo lender'});
  db.saveMaster(user,'parties',{org_id:org.id,name:'Metro Materials',kind:'supplier',contact:'Demo supplier'});
  const today=new Date().toISOString().slice(0,10),start=today.slice(0,7)+'-01';
  const loan=db.loan(user,{org_id:org.id,project_id:project.id,party_id:lender.id,name:'Business expansion loan',start_date:start,due_date:`${+today.slice(0,4)+1}-${today.slice(5)}`,method:'reducing',rate:'12',period:'yearly',compounding:'monthly',schedule:'monthly'});
  const post=(kind,amount,extra={})=>db.post(user,{org_id:org.id,kind,amount,date:start,account_id:bank.id,request_key:randomUUID(),...extra});
  post('opening_cash',25000000);
  post('drawdown',180000000,{loan_id:loan.id,party_id:lender.id,project_id:project.id});
  for(let i=5;i>=1;i--) { const d=new Date(); d.setUTCDate(1); d.setUTCMonth(d.getUTCMonth()-i); const date=d.toISOString().slice(0,10); const p=i%2?project:second; post('invoice',18000000+i*2500000,{date,party_id:customer.id,project_id:p.id}); post('receipt',12000000+i*2000000,{date,party_id:customer.id,project_id:p.id}); post('expense',5000000+i*900000,{date,project_id:p.id,category:i%2?'Materials':'Labour',note:'Sample transaction — replace with your own records'}); }
  post('invoice',42000000,{party_id:customer.id,project_id:project.id}); post('receipt',30000000,{party_id:customer.id,project_id:project.id,reference:'DEMO-RECEIPT'});
  post('expense',8500000,{project_id:project.id,category:'Materials'}); post('expense',4200000,{project_id:second.id,category:'Labour'});
  post('repayment',12000000,{loan_id:loan.id,party_id:lender.id,project_id:project.id,principal:10000000,interest:1800000,fees:200000,category:'Finance costs'});
}
console.log('Owner and organisation created. Demo data: '+(process.env.SEED_DEMO==='1'?'yes':'no'));
db.db.close();
