(function () {
  'use strict';

  var state = {
    maps: [],
    selfSelected: '',
    selfName: '',
    opponentSelected: '',
    opponentName: '',
    bothSelected: false,
    sameSelected: false,
    challenger: '',
    target: ''
  };

  var mapsEl = document.getElementById('maps');
  var selfEl = document.getElementById('selfPick');
  var oppEl = document.getElementById('oppPick');
  var enterBtn = document.getElementById('enter');

  function send(payload) {
    if (typeof window.cefQuery !== 'function') {
      return;
    }
    window.cefQuery({
      request: JSON.stringify(payload),
      onSuccess: function () {},
      onFailure: function () {}
    });
  }

  function findMap(id) {
    for (var i = 0; i < state.maps.length; i++) {
      if (state.maps[i].id === id) return state.maps[i];
    }
    return null;
  }

  function renderCards() {
    mapsEl.innerHTML = '';
    if (state.maps.length === 0) {
      mapsEl.innerHTML = '<div class="empty">服务端尚未下发地图列表…</div>';
      return;
    }
    state.maps.forEach(function (map) {
      var card = document.createElement('div');
      card.className = 'card' + (map.id === state.selfSelected ? ' selected' : '');

      var name = document.createElement('div');
      name.className = 'name';
      name.textContent = map.name;

      var meta = document.createElement('div');
      meta.className = 'meta';

      var size = document.createElement('span');
      size.textContent = map.sizeKm + ' km';

      var cap = document.createElement('span');
      cap.textContent = '容量 ' + map.maxCapacity;

      var tag = document.createElement('span');
      tag.className = 'tag' + (map.isNight ? ' night' : '');
      tag.textContent = map.isNight ? '夜战' : '昼战';

      meta.appendChild(size);
      meta.appendChild(cap);
      meta.appendChild(tag);

      card.appendChild(name);
      card.appendChild(meta);
      card.addEventListener('click', function () {
        state.selfSelected = map.id;
        state.selfName = map.name;
        render();
        send({ action: 'SELECT_MAP', mapId: map.id });
      });
      mapsEl.appendChild(card);
    });
  }

  function renderPicks() {
    var selfName = state.selfName || (findMap(state.selfSelected) || {}).name || '';
    var oppName = state.opponentName || (findMap(state.opponentSelected) || {}).name || '';
    selfEl.innerHTML = '你选择了：' + (selfName
      ? '<span class="val">' + selfName + '</span>' : '<span class="none">—</span>');
    oppEl.innerHTML = '对手选择了：' + (oppName
      ? '<span class="val">' + oppName + '</span>' : '<span class="none">—</span>');
  }

  function render() {
    renderCards();
    renderPicks();
    enterBtn.disabled = !(state.bothSelected && state.sameSelected);
    enterBtn.textContent = enterBtn.disabled ? '等待双方选择同一战场' : '进入配兵';
  }

  window.receiveMapData = function (data) {
    if (!data) return;
    state.maps = data.maps || [];
    state.selfSelected = data.selfSelected || '';
    state.selfName = data.selfName || '';
    state.opponentSelected = data.opponentSelected || '';
    state.opponentName = data.opponentName || '';
    state.bothSelected = !!data.bothSelected;
    state.sameSelected = !!data.sameSelected;
    state.challenger = data.challenger || '';
    state.target = data.target || '';
    document.getElementById('names').textContent =
      state.challenger && state.target ? state.challenger + '  vs  ' + state.target : '';
    render();
  };

  enterBtn.addEventListener('click', function () {
    if (enterBtn.disabled) return;
    send({ action: 'ENTER_FLEET' });
  });

  document.getElementById('return').addEventListener('click', function () {
    send({ action: 'RETURN_TO_LOBBY' });
  });

  render();

  setTimeout(function () {
    send({ action: 'REQUEST_DATA' });
  }, 150);
})();
