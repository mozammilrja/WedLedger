// All tests use loopback endpoints and random identities. No production credentials or service account are used.
import { after, before, test } from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { initializeTestEnvironment, assertFails } from '@firebase/rules-unit-testing';
import {
  getDocFromServer as read, getDocsFromServer as list, setDoc, doc, deleteDoc, collection, collectionGroup,
  updateDoc, query, orderBy, where, limit, serverTimestamp, startAfter, writeBatch, runTransaction,
  disableNetwork, enableNetwork, setLogLevel
} from 'firebase/firestore';
import { tables } from './row-schema.mjs';

const projectId = 'demo-wedledger';
let suite;
const host = '127.0.0.1';
const newId = () => randomUUID();
const actor = () => 'test-' + newId();
const user = (uid, verified = true) => suite.authenticatedContext(uid, {email_verified: verified}).firestore();
const person = () => {
  const uid = actor();
  return {uid, db:user(uid)};
};
// Somebody with an address. Firebase keeps what was typed, so capitals may come along.
const relative = (verified = true) => {
  const uid = actor(), typed = 'Aunt.'+newId().slice(0,8)+'@Example.in';
  return {uid, typed, email:typed.toLowerCase(), db:suite.authenticatedContext(uid,{email:typed,email_verified:verified}).firestore()};
};
const invite = (db,pid,id) => doc(project(db,pid),'invites',id);
const offer = (from,email,options={}) => ({email,from,role:'viewer',family:'bride',event:'',modules:['events'],at:now(),...options});
const joining = (m,id,from,options={}) => ({uid:m.uid,role:'viewer',family:'bride',event:'',modules:['events'],email:m.email,from,invite:id,updatedAt:now(),...options});
async function hosting() {
  const o=relative(), writer=newId(), pid=o.uid+'_'+newId();
  await setDoc(project(o.db,pid),init(o.uid,writer));
  return {...o,writer,pid};
}
function join(m,pid,id,from,options={}) {
  const batch=writeBatch(m.db);
  batch.set(member(m.db,pid,m.uid),joining(m,id,from,options));
  batch.delete(invite(m.db,pid,id));
  return batch.commit();
}
const project = (db, pid) => doc(db,'projects',pid);
const op = (db, pid, id) => doc(project(db,pid),'operations',id);
const row = (db,pid,id,i) => doc(op(db,pid,id),'rows',String(i));
const member = (db,pid,uid) => doc(project(db,pid),'members',uid);
const shared = (db,pid,id) => doc(project(db,pid),'shared',id);
const bookmark = (db,uid,pid) => doc(db,'users',uid,'joined',pid);
const now = serverTimestamp;
const profile = uid => ({uid,updatedAt:now()});
const init = (owner, writer) => ({owner,writer,revision:0,last:'',deleting:false,complete:true,updatedAt:now()});
const grant = (uid, options={}) => ({uid,role:'viewer',family:'bride',event:'sangeet',modules:['finance'],updatedAt:now(),...options});
const message = (author, options={}) => ({author,family:'bride',event:'sangeet',module:'finance',title:'Review requested',note:'Please confirm',at:now(),...options});
function record(table='expenses',key=newId(),override={}) {
  const data = Object.fromEntries(tables.get(table).map(({columnName:c,affinity,notNull})=>[
    c, !notNull ? null : affinity === 'TEXT' ? '' : 0
  ]));
  data[table==='settings'?'name':'id']=key;
  if(table==='audit') { key='1'; data.id=1; }
  if (table!=='weddings') data.weddingId='local-id';
  if ('amount' in data) data.amount=1000;
  return {table,key,deleted:false,data:{...data,...override}};
}
async function create() {
  const {uid,db}=person(), writer=newId(), pid=uid+'_'+newId();
  await setDoc(project(db,pid),init(uid,writer));
  return {uid,db,writer,pid};
}
function stage(tx,p,{id=newId(),base=0,rows=[record()],complete=true,operation={},head={}}={}) {
  const {uid,writer,pid,db}=p;
  tx.update(project(db,pid),{revision:base+1,last:id,complete,updatedAt:now(),...head});
  tx.set(op(db,pid,id),{author:uid,base,revision:base+1,writer,complete,count:rows.length,at:now(),...operation});
  rows.forEach((r,i)=>tx.set(row(db,pid,id,i),r));
}
async function post(p,opts) {
  const batch=writeBatch(p.db);
  stage(batch,p,opts);
  return batch.commit();
}
before(async()=>{
  setLogLevel('silent');
  suite=await initializeTestEnvironment({projectId,firestore:{host,port:8080},database:{host,port:9000}});
});
after(async()=>{await suite?.cleanup()});

test('anonymous and unverified identities cannot open or create cloud data',async()=>{
  const p=await create();
  const anon=suite.unauthenticatedContext().firestore();
  const unverified=user(p.uid,false);
  for (const db of [anon,unverified]) {
    await assertFails(read(project(db,p.pid)));
    await assertFails(setDoc(project(db,p.uid+'_'+newId()),init(p.uid,p.writer)));
    await assertFails(setDoc(doc(db,'users',p.uid),profile(p.uid)));
  }
});

test('self-only UID profile, no email ownership, no credential fields, no user enumeration',async()=>{
  const {uid,db}=person(), other=actor();
  const self=doc(db,'users',uid);
  await setDoc(self,profile(uid));
  await setDoc(self,profile(uid));
  assert.equal((await read(self)).get('uid'),uid);
  await assertFails(setDoc(self,profile(other)));
  await assertFails(setDoc(self,{...profile(uid),email:'fake@example.invalid'}));
  await assertFails(setDoc(self,{uid,updatedAt:new Date(1)}));
  await assertFails(list(query(collection(db,'users'),limit(1))));
  const peer=doc(user(other),'users',uid);
  await assertFails(read(peer)); await assertFails(deleteDoc(peer));
  await deleteDoc(self);
});

test('project owner namespace, revision zero, UUID writer and exact fields',async()=>{
  const {uid,db}=person(), writer=newId();
  const ref=project(db,uid+'_'+newId());
  assert.equal((await read(ref)).exists(),false);
  await assertFails(setDoc(project(db,actor()+'_'+newId()),init(uid,writer)));
  await assertFails(setDoc(project(db,uid+'_invalid'),init(uid,writer)));
  for(const bad of [{owner:actor()},{revision:1},{deleting:true},{writer:'untrusted'},{admin:true},{updatedAt:new Date(2)},{complete:false}]){
    await assertFails(setDoc(ref,{...init(uid,writer),...bad}));
  }
  await setDoc(ref,init(uid,writer));
  await assertFails(updateDoc(ref,{owner:actor(),updatedAt:now()}));
  await assertFails(updateDoc(ref,{revision:1,last:newId(),updatedAt:now()}));
  await assertFails(deleteDoc(ref));
});

test('only owned projects can be queried and only in pages of 50 or fewer',async()=>{
  const p=await create(), peers=user(actor());
  const owned=query(collection(p.db,'projects'),where('owner','==',p.uid));
  assert.equal((await list(query(owned,limit(50)))).size,1);
  await assertFails(list(query(owned,limit(51))));
  await assertFails(list(owned));
  await assertFails(list(query(collection(p.db,'projects'),limit(50))));
  await assertFails(read(project(peers,p.pid)));
  await assertFails(list(query(collection(peers,'projects'),where('owner','==',p.uid),limit(50))));
});

test('a new operation, matching rows and the next revision commit together',async()=>{
  const p=await create(),id=newId();
  await post(p,{id,rows:[record('expenses'),record('allocations')]});
  assert.equal((await read(project(p.db,p.pid))).get('last'),id);
  assert.equal((await read(op(p.db,p.pid,id))).get('count'),2);
  assert.equal((await read(row(p.db,p.pid,id,0))).get('data.amount'),1000);
  await assertFails(post(p,{base:1,id}));
  await assertFails(post(p,{base:0}));
  await assertFails(updateDoc(op(p.db,p.pid,id),{count:7}));
  await assertFails(deleteDoc(op(p.db,p.pid,id)));
  await assertFails(updateDoc(row(p.db,p.pid,id,0),{'data.amount':1}));
  await assertFails(deleteDoc(row(p.db,p.pid,id,0)));
  await assertFails(setDoc(row(p.db,p.pid,id,2),record()));
  assert.equal((await read(project(p.db,p.pid))).get('revision'),1);
});

test('invalid headers and rows fail atomically, leaving the revision unchanged',async()=>{
  const p=await create();
  for(const operation of [{count:0},{count:201},{count:0.5},{author:actor()},{at:new Date(1)},
    {writer:newId()},{revision:2},{base:4},{complete:false},{hack:'no'}]){
    await assertFails(post(p,{operation}));
  }
  const r=record();
  for(const patch of [{table:'scans'},{table:'backups'},{table:'templates'},{key:'forged'},
    {deleted:true},{data:[]},{data:{...r.data,amount:0.1}},{data:{...r.data,amount:'1000'}},
    {data:{...r.data,payload:'unlisted'}},{data:{...r.data,side:false}},{owner:p.uid}]){
    await assertFails(post(p,{rows:[{...r,...patch}]}));
  }
  await assertFails(post(p,{rows:[record('documents',newId(),{text:'private OCR'})]}));
  await assertFails(post(p,{rows:[record(),record()],operation:{count:1}}));
  assert.equal((await read(project(p.db,p.pid))).get('revision'),0);
  await post(p,{rows:[{...r,deleted:true,data:{}}]});
});

test('all allowed Room schemas pass as a single multi-table operation',async()=>{
  const p=await create();
  await post(p,{rows:[...tables.keys()].map(table=>record(table))});
});

test('the largest supported operation accepts 200 rows', async()=>{
  await post(await create(),{rows:Array.from({length:200},()=>record('allocations'))});
});

test('owner switches writer only on a complete boundary and the old writer cannot append',async()=>{
  const p=await create(), device=newId(), ref=project(p.db,p.pid);
  await post(p,{complete:false});
  await assertFails(updateDoc(ref,{writer:device,updatedAt:now()}));
  await assertFails(updateDoc(ref,{complete:true,updatedAt:now()}));
  await post(p,{base:1});
  await updateDoc(ref,{writer:device,updatedAt:now()});
  await assertFails(post(p,{base:2}));
  await post({...p,writer:device},{base:2});
  assert.equal((await read(ref)).get('revision'),3);
});

test('bounded checkpoints read only the remaining operations across pages',async()=>{
  const p=await create(), ops=collection(project(p.db,p.pid),'operations');
  await post(p); await post(p,{base:1}); await post(p,{base:2});
  await assertFails(list(ops)); await assertFails(list(query(ops,limit(201))));
  const first = await list(query(ops,orderBy('revision'),startAfter(1),limit(1)));
  assert.equal(first.docs[0].get('revision'),2);
  const next = await list(query(ops,orderBy('revision'),startAfter(first.docs[0]),limit(2)));
  assert.deepEqual(next.docs.map(d=>d.get('revision')),[3]);
});

for (const table of ['expenses','payments','allocations','stock_moves']) {
  test('concurrent '+table+' operations with the same base cannot both commit',async()=>{
    const p=await create(), peer={...p,db:user(p.uid)};
    const operation=async c=>{
      const id=newId(), entry=record(table);
      await runTransaction(c.db,async tx=>{
        const head=await tx.get(project(c.db,c.pid));
        if(head.get('revision')!==0) throw new Error('base changed; explicit reconciliation required');
        stage(tx,c,{id,rows:[entry]});
      });
    };
    const outcomes=await Promise.allSettled([operation(p),operation(peer)]);
    assert.equal(outcomes.filter(r=>r.status==='fulfilled').length,1);
    const error=outcomes.find(r=>r.status==='rejected').reason;
    assert.ok(error.message.includes('base changed') || ['permission-denied','aborted'].includes(error.code),error.message);
    assert.equal((await read(project(p.db,p.pid))).get('revision'),1);
    const ops=await list(query(collection(project(p.db,p.pid),'operations'),limit(10)));
    assert.equal(ops.size,1);
    const rows=await list(query(collection(ops.docs[0].ref,'rows'),limit(10)));
    assert.equal(rows.docs[0].get('table'),table);
  });
}

test('simultaneous batches without application-side reads still lose the stale revision in Rules',async()=>{
  const p=await create();
  const outcomes=await Promise.allSettled([post(p),post({...p,db:user(p.uid)})]);
  assert.equal(outcomes.filter(r=>r.status==='fulfilled').length,1);
  assert.equal(outcomes.find(r=>r.status==='rejected').reason.code,'permission-denied');
});

test('offline queued commit is rejected after a competing writer advances the base, then a fresh write succeeds',async()=>{
  const p=await create(), offline={...p,db:user(p.uid)};
  const id=newId();
  await disableNetwork(offline.db);
  const pending=assertFails(post(offline,{id}));
  await post(p); await enableNetwork(offline.db);
  await pending;
  assert.equal((await read(op(p.db,p.pid,id))).exists(),false);
  await post(offline,{id,base:1});
  assert.equal((await read(project(p.db,p.pid))).get('revision'),2);
});

test('interrupted acknowledgement recovers by operation ID without appending again',async()=>{
  const p=await create(), id=newId();
  await post(p,{id});
  const receipt=await read(op(user(p.uid),p.pid,id));
  assert.equal(receipt.get('base'),0);
  assert.equal(receipt.get('revision'),1);
  await assertFails(post(p,{id}));
  assert.equal((await read(project(p.db,p.pid))).get('revision'),1);
});

test('only owner issues grants, with valid roles, scopes and modules',async()=>{
  const p=await create(), m=person();
  const ownerRef=member(p.db,p.pid,m.uid), ownRef=member(m.db,p.pid,m.uid);
  assert.equal((await read(ownRef)).exists(),false);
  await assertFails(setDoc(ownRef,grant(m.uid,{role:'admin'})));
  await assertFails(setDoc(member(p.db,p.pid,p.uid),grant(p.uid)));
  for (const bad of [{uid:actor()},{role:'owner'},{family:'other'},{modules:['private']},{modules:['tasks','tasks']},
    {modules:[]},{event:42},{updatedAt:0},{permission:'all'}]) {
    await assertFails(setDoc(ownerRef,grant(m.uid,bad)));
  }
  await setDoc(ownerRef,grant(m.uid,{role:'admin'}));
  await assertFails(updateDoc(ownRef,{family:'both',updatedAt:now()}));
  await assertFails(setDoc(member(m.db,p.pid,p.uid),grant(p.uid)));
  const third=actor();
  await assertFails(setDoc(member(m.db,p.pid,third),grant(third)));
  await assertFails(read(member(m.db,p.pid,third)));
  await assertFails(updateDoc(project(m.db,p.pid),{writer:newId(),updatedAt:now()}));
  assert.equal((await read(ownRef)).get('role'),'admin');
  await setDoc(ownerRef,grant(m.uid,{role:'viewer'}));
  assert.equal((await read(ownRef)).get('role'),'viewer');
  await deleteDoc(ownRef);
  await assertFails(read(project(m.db,p.pid)));
});

test('membership discovery returns only the requesting UID in bounded collection-group queries',async()=>{
  const p=await create(), m=person(), other=actor();
  const members=collectionGroup(m.db,'members');
  await setDoc(member(p.db,p.pid,m.uid),grant(m.uid));
  await setDoc(member(p.db,p.pid,other),grant(other));
  await assertFails(list(query(members,limit(50))));
  await assertFails(list(query(members,where('uid','==',other),limit(50))));
  await assertFails(list(query(members,where('uid','==',m.uid),limit(51))));
  const result=await list(query(members,where('uid','==',m.uid),limit(50)));
  assert.equal(result.size,1); assert.equal(result.docs[0].id,m.uid);
  await assertFails(list(query(collectionGroup(m.db,'rows'),limit(10))));
  await assertFails(list(query(collectionGroup(p.db,'operations'),limit(10))));
  await assertFails(list(query(collectionGroup(m.db,'shared'),limit(10))));
  await assertFails(list(query(collectionGroup(m.db,'shared'),where('author','==',p.uid),limit(10))));
});

test('joined bookmarks are private, require current membership and never confer access',async()=>{
  const p=await create(), m=person(), ref=bookmark(m.db,m.uid,p.pid);
  await assertFails(setDoc(ref,{project:p.pid}));
  await setDoc(member(p.db,p.pid,m.uid),grant(m.uid));
  await assertFails(setDoc(ref,{project:p.pid,role:'owner'}));
  await setDoc(ref,{project:p.pid});
  await assertFails(read(bookmark(p.db,m.uid,p.pid)));
  await deleteDoc(member(p.db,p.pid,m.uid));
  await assertFails(read(project(m.db,p.pid)));
  await deleteDoc(ref);
});

test('private Mahr and canonical snapshots stay owner-only even for an admin',async()=>{
  const p=await create(), other=await create(), m=person(),id=newId();
  await setDoc(member(p.db,p.pid,m.uid),grant(m.uid,{role:'admin',family:'both',event:''}));
  await post(p,{id,rows:[record('mahr'),record('mahr_payments'),record('expenses')]});
  assert.equal((await read(project(m.db,p.pid))).exists(),true);
  await assertFails(read(project(m.db,other.pid)));
  for (const db of [m.db,other.db]) {
    await assertFails(read(op(db,p.pid,id)));
    await assertFails(read(row(db,p.pid,id,0)));
    await assertFails(list(query(collection(op(db,p.pid,id),'rows'),limit(200))));
    await assertFails(post({...p,db},{base:1}));
    await assertFails(deleteDoc(row(db,p.pid,id,0)));
  }
});

const combos = [
  ['admin','guests'],['finance','finance'],['grocery','grocery'],['catering','catering'],
  ['guest','guests'],['contributor','events'],['contributor','tasks'],['viewer','events']
];
for (const [role,module] of combos) {
  test('module, family and event boundaries for '+role+' in '+module,async()=>{
    const p=await create(), m=person(),id=newId();
    await setDoc(member(p.db,p.pid,m.uid),grant(m.uid,{role,modules:[module]}));
    await setDoc(shared(p.db,p.pid,id),message(p.uid,{module}));
    assert.equal((await read(shared(m.db,p.pid,id))).get('module'),module);
    const publish=(patch={})=>setDoc(shared(m.db,p.pid,newId()),message(m.uid,{module,...patch}));
    if (role==='viewer') await assertFails(publish()); else await publish();
    for(const patch of [{family:'groom'},{family:'own'},{family:'both'},{event:'other'},{event:''},
        {module:module==='guests'?'finance':'guests'}]) {
      const forbidden=newId();
      await setDoc(shared(p.db,p.pid,forbidden),message(p.uid,{module,...patch}));
      await assertFails(read(shared(m.db,p.pid,forbidden)));
      await assertFails(publish(patch));
    }
    await assertFails(publish({author:p.uid}));
    await assertFails(deleteDoc(shared(m.db,p.pid,id)));
    await deleteDoc(member(p.db,p.pid,m.uid));
    await assertFails(read(shared(m.db,p.pid,id)));
    await assertFails(publish());
  });
}

test('only the owner writes invitations, to a plain address, with a valid grant and no lies about the sender',async()=>{
  const p=await hosting(), m=relative(), stranger=relative(), id=newId();
  for(const bad of [{email:m.typed},{email:'nobody'},{email:'a b@example.in'},{email:p.email},{from:'other@example.in'},{role:'owner'},
    {family:'all'},{modules:[]},{modules:['private']},{at:0},{title:'Aarav & Meera'}])
    await assertFails(setDoc(invite(p.db,p.pid,newId()),offer(p.typed,m.email,bad)));
  await assertFails(setDoc(invite(p.db,p.pid,'first'),offer(p.typed,m.email)));
  await assertFails(setDoc(invite(stranger.db,p.pid,newId()),offer(stranger.typed,m.email)));
  await setDoc(invite(p.db,p.pid,id),offer(p.typed,m.email));
  await assertFails(updateDoc(invite(p.db,p.pid,id),{role:'admin'}));
  await assertFails(updateDoc(invite(m.db,p.pid,id),{role:'admin'}));
  assert.equal((await list(query(collection(project(p.db,p.pid),'invites'),limit(50)))).size,1);
});

test('an invitation is found by its verified addressee alone',async()=>{
  const p=await hosting(), m=relative(), stranger=relative(), id=newId();
  await setDoc(invite(p.db,p.pid,id),offer(p.typed,m.email));
  const all=db=>collectionGroup(db,'invites');
  const found=await list(query(all(m.db),where('email','==',m.email),limit(50)));
  assert.equal(found.size,1); assert.equal(found.docs[0].get('from'),p.typed);
  await assertFails(list(query(all(m.db),limit(50))));
  await assertFails(list(query(all(m.db),where('email','==',m.email),limit(51))));
  await assertFails(list(query(all(stranger.db),where('email','==',m.email),limit(50))));
  await assertFails(read(invite(stranger.db,p.pid,id)));
  const unverified=suite.authenticatedContext(m.uid,{email:m.typed,email_verified:false}).firestore();
  await assertFails(list(query(all(unverified),where('email','==',m.email),limit(50))));
  await assertFails(deleteDoc(invite(stranger.db,p.pid,id)));
  await deleteDoc(invite(m.db,p.pid,id));
});

test('joining takes exactly what was offered, once',async()=>{
  const p=await hosting(), m=relative(), stranger=relative(), id=newId();
  await setDoc(invite(p.db,p.pid,id),offer(p.typed,m.email));
  for(const more of [{role:'admin'},{family:'both'},{event:'x'},{modules:['events','finance']},{email:stranger.email},{from:m.typed},{uid:stranger.uid},{invite:newId()}])
    await assertFails(join(m,p.pid,id,p.typed,more));
  await assertFails(join(stranger,p.pid,id,p.typed));
  // Without using up the invitation in the same commit nobody gets in.
  await assertFails(setDoc(member(m.db,p.pid,m.uid),joining(m,id,p.typed)));
  await join(m,p.pid,id,p.typed);
  assert.equal((await read(member(m.db,p.pid,m.uid))).get('role'),'viewer');
  assert.equal((await read(project(m.db,p.pid))).exists(),true);
  await assertFails(updateDoc(member(m.db,p.pid,m.uid),{role:'admin',updatedAt:now()}));
  await assertFails(join(m,p.pid,id,p.typed));
  // The owner changes the role, but not who it is; and takes the membership away.
  await updateDoc(member(p.db,p.pid,m.uid),{role:'contributor',updatedAt:now()});
  await assertFails(updateDoc(member(p.db,p.pid,m.uid),{email:stranger.email,updatedAt:now()}));
  await deleteDoc(member(p.db,p.pid,m.uid));
  await assertFails(read(project(m.db,p.pid)));
  await assertFails(join(m,p.pid,id,p.typed));
});

test('an invitation withdrawn, or of a project being deleted, opens nothing',async()=>{
  const p=await hosting(), m=relative(), first=newId(), second=newId();
  await setDoc(invite(p.db,p.pid,first),offer(p.typed,m.email));
  await deleteDoc(invite(p.db,p.pid,first));
  await assertFails(join(m,p.pid,first,p.typed));
  await setDoc(invite(p.db,p.pid,second),offer(p.typed,m.email));
  await updateDoc(project(p.db,p.pid),{deleting:true,updatedAt:now()});
  await assertFails(join(m,p.pid,second,p.typed));
  await assertFails(setDoc(invite(p.db,p.pid,newId()),offer(p.typed,m.email)));
  await deleteDoc(invite(p.db,p.pid,second));
});

test('people leaving find and remove their own posts, and no others',async()=>{
  const p=await create(), m=person(), own=newId(), other=newId();
  await setDoc(member(p.db,p.pid,m.uid),grant(m.uid,{role:'finance'}));
  await setDoc(shared(m.db,p.pid,own),message(m.uid));
  await setDoc(shared(p.db,p.pid,other),message(p.uid));
  await deleteDoc(member(p.db,p.pid,m.uid));
  const mine=await list(query(collectionGroup(m.db,'shared'),where('author','==',m.uid),limit(50)));
  assert.equal(mine.size,1);
  await assertFails(deleteDoc(shared(m.db,p.pid,other)));
  await deleteDoc(shared(m.db,p.pid,own));
  assert.equal((await read(shared(p.db,p.pid,own))).exists(),false);
});
