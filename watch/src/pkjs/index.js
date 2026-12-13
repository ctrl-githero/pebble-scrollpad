var Clay = require('./clay.js');
var clayConfig = require('./config.json');
var clay = new Clay(clayConfig);

// ScrollPad pkjs — runs inside Pebble app on phone.
// Watch Cmd -> HTTP GET http://127.0.0.1:18765/cmd?c=<name> -> companion
// accessibility gesture. Localhost only: no WiFi, no LAN IP, no PIN
// (same approach as Pebble Mouse mainline, simplified to plain HTTP).
var NAMES = ['hello','next','prev','tap','like','vol_up','vol_down'];
var PORT = 18765;

function sendStatus(text) {
  Pebble.sendAppMessage({ Status: text }, function(){}, function(e){
    console.log('status send failed: ' + JSON.stringify(e));
  });
}

function forward(cmd) {
  var name = NAMES[cmd] || ('cmd' + cmd);
  var xhr = new XMLHttpRequest();
  xhr.open('GET', 'http://127.0.0.1:' + PORT + '/cmd?c=' + name, true);
  xhr.timeout = 3000;
  xhr.onload = function() {
    var body = (xhr.responseText || '').trim();
    if (xhr.status === 200 && body.indexOf('OK') === 0) {
      sendStatus('OK ' + name + ' sent');
    } else {
      sendStatus('ERR ' + (body || ('HTTP ' + xhr.status)));
    }
  };
  xhr.onerror = function() { sendStatus('ERR companion unreachable'); };
  xhr.ontimeout = function() { sendStatus('ERR companion timeout'); };
  xhr.send();
}

Pebble.addEventListener('ready', function() {
  console.log('ScrollPad pkjs ready');
  sendStatus('OK pkjs ready');
});

Pebble.addEventListener('appmessage', function(e) {
  var cmd = e.payload.Cmd;
  if (cmd === undefined) cmd = e.payload['10000'];
  console.log('cmd from watch: ' + cmd);
  if (cmd !== undefined) forward(cmd);
});
