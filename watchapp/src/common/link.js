// Penghubung HP <-> jam memakai @system.interconnect.
import interconnect from '@system.interconnect'

let conn = null
let opened = false
let messageHandler = null
let stateHandler = null

function toBytes(raw) {
  if (typeof ArrayBuffer !== 'undefined' && raw instanceof ArrayBuffer) return new Uint8Array(raw)
  if (typeof ArrayBuffer !== 'undefined' && ArrayBuffer.isView && ArrayBuffer.isView(raw)) {
    return new Uint8Array(raw.buffer, raw.byteOffset, raw.byteLength)
  }
  if (raw && typeof raw === 'object' && typeof raw.length === 'number') {
    const a = new Uint8Array(raw.length)
    for (let i = 0; i < raw.length; i++) a[i] = raw[i] & 255
    return a
  }
  return null
}

function utf8Decode(bytes) {
  let out = ''
  let i = 0
  const len = bytes.length
  while (i < len) {
    const b = bytes[i++]
    let cp = 0
    if (b < 128) {
      cp = b
    } else if ((b & 224) === 192 && i < len) {
      cp = ((b & 31) << 6) | (bytes[i++] & 63)
    } else if ((b & 240) === 224 && i + 1 < len) {
      cp = ((b & 15) << 12) | ((bytes[i++] & 63) << 6) | (bytes[i++] & 63)
    } else if ((b & 248) === 240 && i + 2 < len) {
      cp = ((b & 7) << 18) | ((bytes[i++] & 63) << 12) | ((bytes[i++] & 63) << 6) | (bytes[i++] & 63)
    } else {
      cp = 65533
    }
    if (cp > 65535) {
      cp -= 65536
      out += String.fromCharCode(55296 + (cp >> 10), 56320 + (cp & 1023))
    } else {
      out += String.fromCharCode(cp)
    }
  }
  return out
}

function decodePayload(res) {
  let raw = res
  if (res && typeof res === 'object' && Object.prototype.hasOwnProperty.call(res, 'data')) raw = res.data
  if (typeof raw === 'string') {
    try {
      return JSON.parse(raw)
    } catch (e) {
      return null
    }
  }
  if (raw && typeof raw === 'object') {
    if (typeof raw.byteLength === 'number' && typeof raw.length !== 'number') {
      const bytes = toBytes(raw)
      if (bytes) {
        try {
          return JSON.parse(utf8Decode(bytes))
        } catch (e) {
          return null
        }
      }
    }
    if (typeof ArrayBuffer !== 'undefined' && (raw instanceof ArrayBuffer || ArrayBuffer.isView(raw))) {
      const bytes = toBytes(raw)
      if (bytes) {
        try {
          return JSON.parse(utf8Decode(bytes))
        } catch (e) {
          return null
        }
      }
    }
    if (typeof raw.t === 'string') return raw
    if (typeof raw.length === 'number') {
      const bytes = toBytes(raw)
      if (bytes) {
        try {
          return JSON.parse(utf8Decode(bytes))
        } catch (e) {
          return null
        }
      }
    }
  }
  return null
}

function setOpened(v) {
  const next = !!v
  if (next === opened) return
  opened = next
  if (stateHandler) {
    try {
      stateHandler(opened)
    } catch (e) {
      console.log('state handler error ' + e)
    }
  }
}

function getConn() {
  if (conn) return conn
  conn = interconnect.instance()
  conn.onopen = function () {
    setOpened(true)
  }
  conn.onclose = function () {
    setOpened(false)
  }
  conn.onerror = function (e) {
    const code = e && typeof e === 'object' ? e.code : 0
    if (code === 1006) setOpened(false)
  }
  conn.onmessage = function (res) {
    const msg = decodePayload(res)
    if (msg && messageHandler) {
      try {
        messageHandler(msg)
      } catch (e) {
        console.log('message handler error ' + e)
      }
    }
  }
  return conn
}

export function onLinkMessage(cb) {
  messageHandler = cb
  getConn()
}

export function onLinkState(cb) {
  stateHandler = cb
  getConn()
}

export function connect() {
  const c = getConn()
  try {
    c.getReadyState({
      success: function (res) {
        setOpened(!!(res && res.status === 1))
      },
      fail: function () {
        setOpened(false)
      }
    })
  } catch (e) {
    console.log('getReadyState error ' + e)
  }
  return c
}

export function isOpened() {
  return opened
}

export function sendJson(obj, cb) {
  const c = getConn()
  try {
    c.send({
      data: obj,
      success: function () {
        if (cb) cb(true)
      },
      fail: function (data, code) {
        console.log('send ' + (obj && obj.t) + ' gagal ' + code)
        if (cb) cb(false)
      }
    })
  } catch (e) {
    console.log('send error ' + e)
    if (cb) cb(false)
  }
}

export default { onLinkMessage, onLinkState, connect, isOpened, sendJson }
