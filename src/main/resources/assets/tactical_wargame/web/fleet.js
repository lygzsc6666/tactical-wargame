(function () {
  'use strict';

  var state = {
    capacity: 50,
    nation: '',
    ships: [],
    selected: {},      // modelId -> count
    ammo: {},          // modelId -> 带弹量百分比 (10~100)
    submitting: false,
    selfReady: false,
    opponentReady: false
  };

  var usedEl = document.getElementById('used');
  var capEl = document.getElementById('cap');
  var availableEl = document.getElementById('available');
  var selectedEl = document.getElementById('selected');
  var statusEl = document.getElementById('status');
  var readyBtn = document.getElementById('ready');
  var capfill = document.getElementById('capfill');
  var overlay = document.getElementById('overlay');
  var tooltip = document.getElementById('tooltip');

  // ---------------------------------------------------------------- 工具

  function send(payload) {
    var json = JSON.stringify(payload);
    if (typeof window.cefQuery !== 'function') {
      setStatus('错误：window.cefQuery 不存在（MCEF 未就绪）');
      return;
    }
    window.cefQuery({
      request: json,
      onSuccess: function () {},
      onFailure: function (code, msg) { setStatus('发送失败 [' + code + '] ' + msg); }
    });
  }

  function setStatus(text) {
    statusEl.textContent = text;
  }

  function shipById(modelId) {
    for (var i = 0; i < state.ships.length; i++) {
      if (state.ships[i].modelId === modelId) return state.ships[i];
    }
    return null;
  }

  function showTooltip(event, ship) {
    var lines = ship.weapons && ship.weapons.length
      ? ship.weapons.join('\n')
      : '（无出厂武器数据）';
    tooltip.textContent = ship.name + ' — ' + (ship.className || '') + '\n' + lines;
    tooltip.style.display = 'block';
    moveTooltip(event);
  }

  function moveTooltip(event) {
    if (tooltip.style.display !== 'block') return;
    var pad = 14;
    var x = event.clientX + pad;
    var y = event.clientY + pad;
    if (x + tooltip.offsetWidth > window.innerWidth) {
      x = event.clientX - tooltip.offsetWidth - pad;
    }
    if (y + tooltip.offsetHeight > window.innerHeight) {
      y = window.innerHeight - tooltip.offsetHeight - pad;
    }
    tooltip.style.left = Math.max(0, x) + 'px';
    tooltip.style.top = Math.max(0, y) + 'px';
  }

  function hideTooltip() {
    tooltip.style.display = 'none';
  }

  function usedCapacity() {
    var total = 0;
    for (var id in state.selected) {
      if (!state.selected.hasOwnProperty(id)) continue;
      var ship = shipById(id);
      if (ship) total += ship.pointCost * state.selected[id];
    }
    return total;
  }

  function selectedCount() {
    var total = 0;
    for (var id in state.selected) {
      if (state.selected.hasOwnProperty(id)) total += state.selected[id];
    }
    return total;
  }

  // ---------------------------------------------------------------- 渲染

  function renderAvailable() {
    availableEl.innerHTML = '';
    if (state.ships.length === 0) {
      availableEl.innerHTML = '<div class="empty">服务端尚未下发舰船目录…</div>';
      return;
    }
    state.ships.forEach(function (ship) {
      var row = document.createElement('div');
      row.className = 'row';
      if (state.selected[ship.modelId]) row.className += ' selected';

      var name = document.createElement('span');
      name.className = 'name';
      name.textContent = ship.name;

      var meta = document.createElement('span');
      meta.className = 'meta';
      meta.textContent = ship.className || '';
      meta.title = (ship.weapons || []).join('\n');

      var cost = document.createElement('span');
      cost.className = 'cost';
      cost.textContent = ship.pointCost + ' pt';

      row.appendChild(name);
      row.appendChild(meta);
      row.appendChild(cost);
      row.addEventListener('click', function () { addShip(ship.modelId); });
      row.addEventListener('mouseenter', function (event) { showTooltip(event, ship); });
      row.addEventListener('mousemove', moveTooltip);
      row.addEventListener('mouseleave', hideTooltip);
      availableEl.appendChild(row);
    });
  }

  function renderSelected() {
    selectedEl.innerHTML = '';
    var any = false;
    for (var id in state.selected) {
      if (!state.selected.hasOwnProperty(id)) continue;
      var ship = shipById(id);
      if (!ship) continue;
      let rid = id;
      any = true;

      var row = document.createElement('div');
      row.className = 'row selected';

      var name = document.createElement('span');
      name.className = 'name';
      name.textContent = ship.name;

      var cost = document.createElement('span');
      cost.className = 'cost';
      cost.textContent = (ship.pointCost * state.selected[id]) + ' pt';

      var count = document.createElement('span');
      count.className = 'count';
      count.textContent = 'x' + state.selected[id];

      var ammoSel = document.createElement('select');
      ammoSel.title = '带弹量（占满载比例）';
      ammoSel.style.cssText = 'width:58px;font-size:11px;margin-left:4px;';
      for (var pct = 10; pct <= 100; pct += 10) {
        var opt = document.createElement('option');
        opt.value = String(pct); opt.textContent = pct + '%';
        if (pct === (state.ammo[rid] || 100)) opt.selected = true;
        ammoSel.appendChild(opt);
      }
      ammoSel.addEventListener('click', function (ev) { ev.stopPropagation(); });
      ammoSel.addEventListener('change', function (ev) {
        state.ammo[rid] = Number(this.value) || 100;
        ev.stopPropagation();
      });
      var ammoLbl = document.createElement('span');
      ammoLbl.textContent = '弹';
      ammoLbl.style.cssText = 'font-size:11px;color:#9fb8c5;margin-left:4px;';

      row.appendChild(name);
      row.appendChild(cost);
      row.appendChild(count);
      row.appendChild(ammoLbl);
      row.appendChild(ammoSel);
      row.addEventListener('click', function (ev) {
        if (ev.target === ammoSel || ammoSel.contains(ev.target)) return;
        removeShip(rid);
      });
      selectedEl.appendChild(row);
    }
    if (!any) {
      selectedEl.innerHTML = '<div class="empty">尚未选择舰船</div>';
    }
  }

  function render() {
    var used = usedCapacity();
    usedEl.textContent = used;
    capEl.textContent = state.capacity;
    var pct = state.capacity > 0 ? Math.min(100, used / state.capacity * 100) : 0;
    capfill.style.width = pct + '%';
    capfill.className = 'capfill' + (used > state.capacity ? ' over' : '');
    renderAvailable();
    renderSelected();
    readyBtn.disabled = state.submitting || selectedCount() === 0;
    readyBtn.textContent = state.selfReady ? '已就绪' : (state.submitting ? '提交中…' : '准备就绪');
    overlay.classList.toggle('show', state.selfReady);
  }

  // ---------------------------------------------------------------- 交互

  function addShip(modelId) {
    var ship = shipById(modelId);
    if (!ship) return;
    if (usedCapacity() + ship.pointCost > state.capacity) {
      setStatus('容量不足：需要 ' + ship.pointCost + ' pt，剩余 ' + (state.capacity - usedCapacity()) + ' pt');
      return;
    }
    if (!state.selected[modelId]) state.ammo[modelId] = 100;
    state.selected[modelId] = (state.selected[modelId] || 0) + 1;
    setStatus('已加入 ' + ship.name);
  
  render();
  }

  function removeShip(modelId) {
    if (!state.selected[modelId]) return;
    state.selected[modelId] -= 1;
    if (state.selected[modelId] <= 0) delete state.selected[modelId];
    setStatus('已移除');
  
  render();
  }

  readyBtn.addEventListener('click', function () {
    if (state.submitting) return;
    var list = [];
    for (var id in state.selected) {
      if (state.selected.hasOwnProperty(id)) {
        list.push({ modelId: id, count: state.selected[id], ammoLoad: (state.ammo[id] || 100) / 100 });
      }
    }
    if (list.length === 0) {
      setStatus('至少选择一艘舰船');
      return;
    }
    send({ action: 'READY', selectedShips: list });
  });

  document.getElementById('return').addEventListener('click', function () {
    send({ action: 'RETURN_TO_JAVA' });
  });

  // ---------------------------------------------------------------- Java -> JS

  window.receiveData = function (data) {
    if (!data) return;
    state.capacity = data.maxCapacity || state.capacity;
    state.nation = data.nation || '';
  refreshNationTabs();
    state.ships = data.ships || [];
    state.submitting = !!data.submitting;
    state.selfReady = !!data.selfReady;
    state.opponentReady = !!data.opponentReady;
  
  render();
  };

  window.onStatus = function (payload) {
    if (payload && payload.text) setStatus(payload.text);
  };

  window.onAck = function (ok, reason) {
    state.submitting = false;
    setStatus(ok ? '配兵已确认' : (reason || '配兵被拒绝'));
  
  render();
  };


  render();

  // 页面就绪后主动向 Java 要一次数据。
  // 服务端目录包可能比页面脚本更早到达，那次 window.receiveData 还不存在，
  // 所以这里补一次请求，避免列表永远空白。
  setTimeout(function () {
    send({ action: 'REQUEST_DATA' });
  }, 150);
  // 国家切换
  var natBtns = document.querySelectorAll('.nat');
  Array.prototype.forEach.call(natBtns, function (btn) {
    btn.addEventListener('click', function () {
      if (state.nationLocked) return;
      var id = btn.getAttribute('data-nation');
      state.selected = {};
      state.ammo = {};
      send({ action: 'REQUEST_DATA', nation: id });
      setStatus('正在切换国家: ' + id.toUpperCase());
    });
  });
  function refreshNationTabs() {
    Array.prototype.forEach.call(natBtns, function (btn) {
      btn.classList.toggle('active', btn.getAttribute('data-nation') === state.nation);
    });
  }
  // 强制先选国家
  var gateEl = document.getElementById('nationGate');
  Array.prototype.forEach.call(document.querySelectorAll('.ng-btn'), function (btn) {
    btn.addEventListener('click', function () {
      var id = btn.getAttribute('data-nation');
      state.nation = id;
      state.selected = {};
      state.ammo = {};
      gateEl.classList.add('hidden');
      state.nationLocked = true;
      var nav = document.getElementById('nations');
      if (nav) nav.classList.add('locked');
      send({ action: 'REQUEST_DATA', nation: id });
      setStatus('已选择 ' + id.toUpperCase() + '，正在加载舰船…');
      refreshNationTabs();
    });
  });
})();
