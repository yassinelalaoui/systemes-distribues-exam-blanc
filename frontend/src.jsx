import React, {useEffect, useState} from 'react';
import {createRoot} from 'react-dom/client';
import Keycloak from 'keycloak-js';
import './style.css';

const auth = new Keycloak({url:'http://localhost:18180', realm:'glsid', clientId:'orders-ui'});
const samples = {
  customer: {nom:'Client exemple',adresse:'Casablanca',email:'client@example.org',telephone:'0600000000'},
  category: {nom:'Informatique',description:'Matériel informatique'},
  inventory: {nom:'Clavier',categoryId:'',prix:150,quantite:10,etat:'DISPONIBLE'},
  order: {customerId:'',dateLivraison:'2027-01-15',adresseLivraison:'Casablanca',lignes:[{productId:'',quantite:2,prixUnitaire:150,remise:0}]}
};
function App() {
  const [kind,setKind]=useState('customer'), [body,setBody]=useState(JSON.stringify(samples.customer,null,2));
  const [rows,setRows]=useState([]), [message,setMessage]=useState(''), [orderId,setOrderId]=useState(''), [status,setStatus]=useState('ACTIVE');
  async function request(path,options={}) {
    await auth.updateToken(30);
    const response=await fetch('/api/'+path,{...options,headers:{'Content-Type':'application/json',Authorization:'Bearer '+auth.token}});
    const text=await response.text();
    if (!response.ok) throw new Error(response.status+' '+text);
    return text ? JSON.parse(text) : null;
  }
  async function refresh() {
    try { setRows(await request(kind)); setMessage(''); } catch(e) {setMessage(e.message);}
  }
  useEffect(()=>{refresh();},[kind]);
  function select(k) {setKind(k); setRows([]); setBody(JSON.stringify(samples[k]||{},null,2));}
  async function create() {
    try {const result=await request(kind,{method:'POST',body:JSON.stringify(JSON.parse(body))});
      setMessage('Créé : '+result.id); setTimeout(refresh,1200);
    } catch(e) {setMessage(e.message);}
  }
  async function transition() {
    try {await request('order/'+encodeURIComponent(orderId),{method:'PATCH',body:JSON.stringify({status})}); setMessage('Statut envoyé'); setTimeout(refresh,1200);}
    catch(e) {setMessage(e.message);}
  }
  return <main><header><h1>Gestion des commandes</h1><button onClick={()=>auth.logout()}>Déconnexion</button></header>
    <nav>{['customer','category','inventory','order','analytics'].map(k=><button key={k} className={kind===k?'selected':''} onClick={()=>select(k)}>{k}</button>)}</nav>
    <section><h2>{kind}</h2><button onClick={refresh}>Actualiser</button>
      <pre>{JSON.stringify(rows,null,2)}</pre></section>
    {kind!=='analytics' && <section><h2>Créer</h2><textarea value={body} onChange={e=>setBody(e.target.value)} /><button onClick={create}>Envoyer</button></section>}
    {kind==='order' && <section><h2>Changer le statut</h2><input placeholder="Identifiant commande" value={orderId} onChange={e=>setOrderId(e.target.value)}/>
      <select value={status} onChange={e=>setStatus(e.target.value)}>{['ACTIVE','ABANDONNE','EN_PREPARATION','EXPEDIE','LIVRE'].map(s=><option key={s}>{s}</option>)}</select><button onClick={transition}>Appliquer</button></section>}
    <p role="status">{message}</p></main>;
}
auth.init({onLoad:'login-required',pkceMethod:'S256'}).then(ok=>{if(ok) createRoot(document.getElementById('root')).render(<App/>);})
  .catch(e=>{document.getElementById('root').textContent='Connexion impossible : '+e.message;});
