import { Store } from './store.mjs';
import { resolve } from 'node:path';
const store=new Store(process.env.DB_PATH||resolve('data/ledgerly.db'));
try {
  const exists=!!store.one("SELECT id FROM users WHERE role='owner'");
  if(process.argv.includes('--check')) console.log(exists?'ready':'empty');
  else if(exists) console.log('Existing owner preserved.');
  else {
    let input='';for await(const part of process.stdin){input+=part;if(input.length>4096)throw new Error('Setup input too long');}
    const [name,email,password,organisation]=input.split('\n');
    if(!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email||''))throw new Error('A valid owner email is required');
    store.atomic(()=>{
      const user=store.createOwner(name,email,password);
      const org=store.saveMaster(user,'organisations',{name:organisation});
      for(const [name,kind] of [['Primary bank account','bank'],['Cash in hand','cash']])store.saveMaster(user,'accounts',{org_id:org.id,name,kind});
    });
    console.log('Owner and clean organisation created. No demo data.');
  }
} finally {store.db.close();}
