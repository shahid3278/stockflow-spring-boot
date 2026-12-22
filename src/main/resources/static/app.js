'use strict';
const $ = id => document.getElementById(id);
const esc = text => String(text).replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;');
const money = value => Number(value).toLocaleString('en-IN',{style:'currency',currency:'INR'});
const date = value => new Date(value).toLocaleString('en-IN',{dateStyle:'medium', timeStyle:'short'});
let products = [], orders = [], page = 'products', pending = false;
const available = () => products.filter(item => item.stock > 0);
const find = id => products.find(item => item.id === Number(id));
const sum = (rows, fn) => rows.reduce((n,row) => n + fn(row), 0);

async function request(path, body) {
  const response = await fetch('/api/' + path, body === undefined ? {cache:'no-store'} : {
    method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify(body)
  });
  const result = await response.json();
  if (!response.ok) throw Error(result.detail || 'Request failed. Refresh and try again.');
  return result;
}

async function refresh() {
  $('refresh').disabled = true;
  try {
    [products, orders] = await Promise.all([request('products'), request('orders')]);
    $('sync').textContent = 'Synced ' + new Date().toLocaleTimeString([], {hour:'2-digit',minute:'2-digit'});
    $('sync').className = 'ready';
    render();
  } catch (e) {
    $('sync').textContent = 'Offline';
    $('sync').className = '';
    $('message').textContent = 'Refresh failed. Check the server before trying again.';
  } finally {
    $('refresh').disabled = false;
  }
}

function render() {
  const inventory = page === 'products';
  const active = orders.filter(o => !o.cancelled);
  const low = products.filter(p => p.low).length;
  const metrics = [
    ['On hand', sum(products,p=>p.stock).toLocaleString('en-IN'), products.length + ' distinct SKUs'],
    ['Stock value', money(sum(products,p=>p.stock*p.price)), 'At unit price'],
    ['Low stock', low, products.filter(p=>!p.stock).length + ' out of stock'],
    ['Active orders', active.length, money(sum(active,o=>o.total)) + ' allocated']
  ];
  $('metrics').innerHTML = metrics.map(([label,value,note],i) =>
    `<article class="${i===2 && low?'warn':''}"><small>${label.toUpperCase()}</small>
      <b>${value}</b><span>${note}</span></article>`).join('');
  const query = $('search').value.trim().toLowerCase();
  const filter = $('filter').value;
  const titles = inventory ? ['Product / SKU','Unit price','On hand','Alert at','Status','']
                           : ['Order','Placed','Units','Total','Status',''];
  $('columns').innerHTML = '<tr>'+titles.map(t=>`<th>${t}</th>`).join('')+'</tr>';
  const matches = p => (p.name+' '+p.sku).toLowerCase().includes(query);
  const list = inventory ?
    products.filter(p=>matches(p) && (!filter || (filter==='low' ? p.low : filter==='out' ? !p.stock : !p.low))) :
    orders.filter(o=>(('#'+o.id).includes(query) || o.lines.some(matches)) &&
      (!filter || (filter==='cancelled')===Boolean(o.cancelled)));
  $('rows').innerHTML = list.map(inventory ? productRow : orderRow).join('');
  $('count').textContent = `Showing ${list.length} of ${inventory ? products.length : orders.length} ${page}`;
  $('empty').hidden = list.length > 0;
  $('empty').textContent = query || filter ? 'No matches. Try a different search or status.' :
    inventory ? 'Add a product to start tracking stock.' : 'Create an order to see its receipt here.';
  $('newOrder').disabled = !available().length;
}

function productRow(p) {
  const status = !p.stock ? 'Out of stock' : p.low ? 'Low stock' : 'In stock';
  return `<tr><td><strong>${esc(p.name)}</strong><code>${esc(p.sku)}</code></td>
    <td>${money(p.price)}</td><td><b>${p.stock}</b></td><td>${p.threshold}</td>
    <td><span class="pill ${!p.stock?'out':p.low?'low':''}">${status}</span></td>
    <td><button data-restock="${p.id}">Restock</button></td></tr>`;
}

function orderRow(o) {
  return `<tr><td><strong>#${o.id}</strong></td><td>${date(o.placed)}</td>
    <td>${sum(o.lines,l=>l.quantity)}</td><td>${money(o.total)}</td>
    <td><span class="pill ${o.cancelled?'out':''}">${o.cancelled?'Cancelled':'Active'}</span></td>
    <td><button data-order="${o.id}">Details</button></td></tr>`;
}

function navigate(name) {
  page = name;
  const inventory = name === 'products';
  document.querySelectorAll('nav button').forEach(b=>b.setAttribute('aria-pressed',b.dataset.page===page));
  $('heading').textContent = inventory ? 'Inventory' : 'Order history';
  $('search').value = '';
  $('search').placeholder = inventory ? 'Search by name or SKU' : 'Search by order number, product or SKU';
  $('filter').innerHTML = '<option value="">All statuses</option>' + (inventory ?
    '<option value="low">At or below alert</option><option value="out">Out of stock</option><option value="ok">In stock</option>' :
    '<option value="active">Active</option><option value="cancelled">Cancelled</option>');
  render();
}

function edit(title, html, label, action) {
  if (pending || $('modal').open) return;
  $('dialogTitle').textContent = title;
  $('fields').innerHTML = html;
  $('error').textContent = '';
  $('submit').className = 'primary';
  $('submit').textContent = label;
  $('submit').disabled = false;
  $('editor').onsubmit = async event => {
    event.preventDefault();
    if (pending) return;
    pending = $('submit').disabled = $('close').disabled = true;
    try {
      const message = await action(new FormData($('editor')));
      $('modal').close();
      if (message) {
        $('message').textContent = message;
        await refresh();
      }
    } catch(e) {
      $('error').textContent = e.message;
    } finally {
      pending = $('submit').disabled = $('close').disabled = false;
    }
  };
  $('modal').showModal();
}

$('newProduct').onclick = () => edit('Add product', `
  <label>Name<input name="name" maxlength="100" required></label>
  <label>SKU<input name="sku" maxlength="32" required placeholder="e.g. DSK-101"></label>
  <label>Unit price (₹)<input type="number" min=".01" step=".01" name="price" required></label>
  <label>Opening stock<input type="number" min="0" value="0" name="stock" required></label>
  <label>Low stock alert at<input type="number" min="0" value="5" name="threshold" required></label>`,
  'Add product', async data=>{
    const item = Object.fromEntries(data);
    await request('products',{...item,sku:item.sku.trim(),stock:+item.stock,threshold:+item.threshold});
    navigate('products');
    return 'Product added.';
  });

function restock(item) {
  edit('Restock '+item.sku, `<p>${esc(item.name)} · ${item.stock} on hand</p>
    <label>Units received<input type="number" min="1" max="1000000" name="quantity" required></label>`,
    'Add stock', async data=>{
      const updated = await request(`products/${item.id}/restock`,{quantity:+data.get('quantity')});
      return updated.sku+' now has '+updated.stock+' units.';
    });
}

function newLine() {
  const used = Array.from(document.querySelectorAll('.line select'), s=>+s.value);
  const next = available().find(p=>!used.includes(p.id));
  if (!next) return;
  const line = document.createElement('div');
  line.className = 'line';
  line.innerHTML = `<select aria-label="Product">${available().map(p=>
    `<option value="${p.id}">${esc(p.sku)} · ${esc(p.name)} (${p.stock} left)</option>`).join('')}</select>
    <input type="number" aria-label="Quantity" min="1" required value="1">
    <button type="button" aria-label="Remove line">×</button>`;
  line.querySelector('select').value = next.id;
  line.querySelector('button').onclick = ()=>{line.remove();updateCart()};
  $('cart').append(line);
  updateCart();
}

function updateCart() {
  const lines = Array.from(document.querySelectorAll('.line'), row=>{
    const productId = +row.querySelector('select').value;
    const input = row.querySelector('input');
    input.max = Math.min(1000000,find(productId).stock);
    return {productId,quantity:+input.value};
  });
  const unique = new Set(lines.map(l=>l.productId));
  $('addLine').disabled = unique.size>=available().length || lines.length>=50;
  $('error').textContent = unique.size!==lines.length ? 'Use one line per product.' : '';
  $('total').textContent = money(sum(lines,l=>find(l.productId).price*l.quantity));
  $('submit').disabled = pending || !lines.length || unique.size!==lines.length;
  return lines;
}

$('newOrder').onclick = ()=>{
  edit('New order', `<p class="hint">Choose products and quantities. Placing the order deducts stock immediately.</p>
    <div id="cart"></div><button id="addLine" type="button">+ Add line</button>
    <p class="detail" style="margin-top:20px">Order total <b id="total"></b></p>`,
    'Place order', async ()=>{
      const sale = await request('orders',{lines:updateCart()});
      navigate('orders');
      return 'Order #'+sale.id+' placed.';
    });
  $('cart').oninput = updateCart;
  $('addLine').onclick = newLine;
  newLine();
};

async function receipt(id) {
  const o = await request('orders/'+id);
  const items = o.lines.map(l=>`<div class="detail"><span>${esc(l.name)}<br>
    <code>${esc(l.sku)} · ${l.quantity} × ${money(l.price)}</code></span><b>${money(l.amount)}</b></div>`).join('');
  edit('Order #'+id, `<p class="hint">Placed ${date(o.placed)}</p>${items}
    <div class="detail">Total <b>${money(o.total)}</b></div>
    <p class="hint">${o.cancelled?'Cancelled '+date(o.cancelled):'Cancelling restores all units to stock.'}</p>`,
    o.cancelled?'Close':'Cancel order', async ()=>{
      if (o.cancelled) return;
      if (!confirm('Cancel order #'+id+' and return all items to stock?')) throw Error('Order unchanged.');
      await request(`orders/${id}/cancel`,{});
      return 'Order #'+id+' cancelled. Stock restored.';
    });
  if (!o.cancelled) $('submit').className = 'danger';
}

$('rows').onclick = event=>{
  const target = event.target.dataset;
  if (target.restock) restock(find(target.restock));
  if (target.order) receipt(target.order).catch(e=>$('message').textContent=e.message);
};
$('close').onclick = ()=>$('modal').close();
$('modal').oncancel = e=>{if(pending)e.preventDefault()};
$('search').oninput = $('filter').onchange = render;
$('refresh').onclick = ()=>{$('message').textContent='';refresh()};
document.querySelectorAll('nav button').forEach(b=>b.onclick=()=>navigate(b.dataset.page));
navigate('products');
refresh();
