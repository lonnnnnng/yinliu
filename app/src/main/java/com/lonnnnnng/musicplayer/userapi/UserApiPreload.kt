package com.lonnnnnng.musicplayer.userapi

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal fun buildUserApiPreload(script: UserApiScript, hostKey: String): String {
    val scriptInfo = buildJsonObject {
        put("name", script.name)
        put("description", script.description)
        put("version", script.version.orEmpty())
        put("author", script.author.orEmpty())
        put("homepage", script.homepage.orEmpty())
        put("rawScript", script.rawScript)
    }
    return """
        (() => {
          const nativeCall = globalThis.__lx_native_call__;
          const hostKey = ${Json.encodeToString(hostKey)};
          delete globalThis.__lx_native_call__;
          const bridge = (action, data) => {
            const result = JSON.parse(nativeCall(action, JSON.stringify(data), hostKey));
            if (result.error) throw new Error(result.error);
            return result.value;
          };
          const message = e => e && e.message ? e.message : String(e);
          const timers = new Map();
          const requests = new Map();
          let nextId = 1;
          globalThis.console = {};
          for (const level of ['log', 'info', 'warn', 'error', 'debug', 'group', 'groupEnd']) {
            globalThis.console[level] = (...args) => bridge('log', { level, text: args.map(String).join(' ').slice(0, 2048) });
          }
          globalThis.setTimeout = (callback, timeout = 0, ...params) => {
            if (typeof callback !== 'function') throw new Error('callback required a function');
            if (typeof timeout !== 'number' || !Number.isFinite(timeout) || timeout < 0) throw new Error('timeout required a non-negative number');
            const id = nextId++;
            timers.set(id, { callback, params, owner: bridge('owner', {}) });
            bridge('setTimeout', { id, delay: Math.min(Math.trunc(timeout), 2147483647) });
            return id;
          };
          globalThis.clearTimeout = id => {
            if (!timers.delete(id)) return;
            bridge('clearTimeout', { id });
          };
          const bytes = input => {
            if (Array.isArray(input)) return Array.from(new Uint8Array(input));
            if (ArrayBuffer.isView(input)) return Array.from(new Uint8Array(input.buffer, input.byteOffset, input.byteLength));
            if (input instanceof ArrayBuffer) return Array.from(new Uint8Array(input));
            throw new Error('Input is not a valid buffer');
          };
          const buffer = {
            from(input, encoding = 'utf8') {
              if (typeof input === 'string') return new Uint8Array(bridge('decode', { value: input, encoding }));
              return new Uint8Array(bytes(input));
            },
            bufToString(input, format = 'utf8') {
              if (format === 'binary') { bytes(input); return input; }
              return bridge('encode', { bytes: bytes(input), encoding: format });
            }
          };
          const binaryInput = input => typeof input === 'string' ? bytes(buffer.from(input)) : bytes(input);
          const crypto = {
            md5(value) {
              if (typeof value !== 'string') throw new Error('param required a string');
              // long: 原版跨桥 URI 编码会拒绝孤立代理项；保持该异常门槛，正常 Unicode 仍交给 UTF-8 MD5。
              encodeURIComponent(value);
              return bridge('md5', { value });
            },
            randomBytes(size) {
              const number = +size;
              const count = Number.isNaN(number) ? 0 : Math.trunc(number);
              if (!Number.isFinite(count) || count < 0 || count > 1048576) throw new RangeError('Invalid random byte count');
              return new Uint8Array(bridge('randomBytes', { size: count }));
            },
            aesEncrypt(input, mode, key, iv) {
              return new Uint8Array(bridge('aesEncrypt', {
                bytes: binaryInput(input), mode, key: binaryInput(key),
                iv: mode === 'aes-128-cbc' ? binaryInput(iv) : []
              }));
            },
            rsaEncrypt(input, key) {
              if (typeof key !== 'string') throw new Error('Invalid RSA key');
              return new Uint8Array(bridge('rsaEncrypt', { bytes: binaryInput(input), key }));
            }
          };
          const EVENT_NAMES = { request: 'request', inited: 'inited', updateAlert: 'updateAlert', showConfigView: 'showConfigView' };
          let requestHandler = null;
          let configHandler = null;
          let configWaiter = null;
          let configView = null;
          const acceptConfigView = view => {
            if (!configWaiter) throw new Error('Configuration was not requested');
            if (!view || !Array.isArray(view.config) || view.config.length > 20 || typeof view.onSave !== 'function') throw new Error('Invalid configuration view');
            const keys = new Set();
            const config = view.config.map(field => {
              if (!field || typeof field.key !== 'string' || !field.key || field.key.length > 128 || keys.has(field.key) || ['__proto__','constructor','prototype'].includes(field.key)) throw new Error('Invalid configuration key');
              if (!['input','password'].includes(field.type || 'input')) throw new Error('Unsupported configuration type: ' + field.type);
              keys.add(field.key);
              return { key:field.key, type:field.type || 'input', title:String(field.title || field.key).slice(0,128),
                placeholder:String(field.placeholder || '').slice(0,256), description:String(field.description || '').slice(0,1024), value:String(field.value == null ? '' : field.value).slice(0,4096) };
            });
            configView = { id:nextId++, title:String(view.title || '音源配置').slice(0,128), config, onSave:view.onSave };
            configWaiter.resolve({id:configView.id,title:configView.title,config});
            configWaiter = null;
          };
          const openConfig = () => new Promise((resolve,reject) => {
            if (!configHandler) { reject(new Error('此音源未提供配置项')); return; }
            const waiter = {resolve,reject};
            configWaiter = waiter;
            Promise.resolve().then(() => configHandler()).then(view => {
              if (view && configWaiter === waiter) acceptConfigView(view);
            }).catch(error => { if (configWaiter === waiter) { waiter.reject(error); configWaiter=null; } });
          });
          const saveConfig = (id, values) => {
            if (!configView || configView.id !== id) throw new Error('配置已过期，请重新打开');
            const accepted = Object.create(null);
            for (const field of configView.config) {
              if (typeof values[field.key] !== 'string' || values[field.key].length > 4096) throw new Error('Invalid value: ' + field.key);
              accepted[field.key] = values[field.key];
            }
            return Promise.resolve(configView.onSave(accepted)).then(result => {
              if (result && result.result === false) return {result:false,message:String(result.message || '配置未保存').slice(0,1024)};
              return {result:true,message:String(result && result.message || '配置已保存').slice(0,1024)};
            });
          };
          let initialized = false;
          let updateShown = false;
          globalThis.lx = {
            EVENT_NAMES, utils: { crypto, buffer },
            currentScriptInfo: ${Json.encodeToString(scriptInfo)}, version: '2.0.0', env: 'mobile',
            request(url, options = {}, callback) {
              if (typeof callback !== 'function') throw new Error('request callback required a function');
              const id = nextId++;
              const normalized = { ...options, headers: {}, binary: options.binary === true };
              for (const [key, value] of Object.entries(options.headers || {})) normalized.headers[key] = String(value);
              normalized.method = options.method || 'GET';
              normalized.timeout = typeof options.timeout === 'number' && options.timeout > 0
                ? Math.min(Math.trunc(options.timeout), 60000) : null;
              if (Array.isArray(options.body) || ArrayBuffer.isView(options.body) || options.body instanceof ArrayBuffer) {
                normalized.bodyBase64 = buffer.bufToString(options.body, 'base64');
                delete normalized.body;
              }
              requests.set(id, { callback, owner: bridge('owner', {}) });
              try { bridge('httpRequest', { id, url, options: normalized }); }
              catch (error) { requests.delete(id); callback(error, null, null); }
              return () => {
                if (!requests.delete(id)) return;
                bridge('cancelRequest', { id });
                // long: 显式取消也结束脚本的 Promise，且先移除回调，防止迟到的网络结果重复通知。
                callback(new Error('Request canceled'), null, null);
              };
            },
            on(eventName, handler) {
              if (typeof handler !== 'function') return Promise.reject(new Error('Handler must be a function'));
              if (eventName === EVENT_NAMES.request) requestHandler = handler;
              else if (eventName === EVENT_NAMES.showConfigView) { configHandler = handler; bridge('configSupport', {}); }
              else return Promise.reject(new Error('Unsupported event or handler: ' + eventName));
              return Promise.resolve();
            },
            send(eventName, data) {
              try {
                if (eventName === EVENT_NAMES.inited) {
                  if (initialized) throw new Error('Script is inited');
                  bridge('init', data); initialized = true;
                } else if (eventName === EVENT_NAMES.updateAlert) {
                  if (updateShown) throw new Error('The update alert can only be called once.');
                  updateShown = true;
                  if (!data || typeof data !== 'object') throw new Error('parameter format error.');
                  if (!data.log || typeof data.log !== 'string') throw new Error('log is required.');
                  bridge('updateAlert', {log:data.log.length > 1024 ? data.log.slice(0,1024)+'...' : data.log,
                    updateUrl:typeof data.updateUrl === 'string' ? data.updateUrl : null});
                } else if (eventName === EVENT_NAMES.showConfigView) {
                  try { acceptConfigView(data); }
                  catch (error) { if (configWaiter) { configWaiter.reject(error); configWaiter=null; } throw error; }
                } else { throw new Error('Unsupported event: ' + eventName); }
                return Promise.resolve();
              } catch (error) { return Promise.reject(error); }
            }
          };
          globalThis.__lx_dispatch__ = (key, event, data) => {
            if (key !== hostKey) throw new Error('Invalid host event token');
            if (event === 'timer') {
              const timer = timers.get(data.id);
              if (!timer) return;
              timers.delete(data.id);
              timer.callback(...timer.params);
            } else if (event === 'http') {
              const pending = requests.get(data.id);
              if (!pending) return;
              const callback = pending.callback;
              requests.delete(data.id);
              if (data.error) { callback(new Error(data.error), null, null); return; }
              const response = data.response;
              let body;
              if (response.bodyBase64 != null) body = buffer.from(response.bodyBase64, 'base64');
              else {
                body = response.bodyText || '';
                try { body = JSON.parse(body); } catch (_) {}
              }
              callback(null, { statusCode: response.statusCode, statusMessage: response.statusMessage, headers: response.headers, body }, body);
            } else if (event === 'discard') {
              for (const [id, timer] of timers) if (timer.owner === data.owner) timers.delete(id);
              for (const [id, request] of requests) if (request.owner === data.owner) requests.delete(id);
              configWaiter = null;
            } else if (['request','configOpen','configSave','configRestore'].includes(event)) {
              // long: 不把待完成的 Promise 作为 evaluate 返回值；结果单独上报，JS 锁才能让给定时器和 HTTP 回调。
              Promise.resolve().then(() => {
                if (event === 'configOpen') return openConfig();
                if (event === 'configSave') return saveConfig(data.viewId, data.values);
                if (event === 'configRestore') return openConfig().then(view => {
                  const values = Object.create(null);
                  for (const field of view.config) values[field.key] = typeof data.values[field.key] === 'string' ? data.values[field.key] : field.value;
                  return saveConfig(view.id, values).then(result => { if (!result.result) throw new Error(result.message); return result; });
                });
                if (!requestHandler) throw new Error('Request event is not defined');
                return requestHandler.call(globalThis.lx, data.payload);
              }).then(value => bridge('response', { id: data.id, ok: true, value }))
                .catch(error => bridge('response', { id: data.id, ok: false, error: message(error) }));
            }
          };
          // long: 在所有宿主函数安装后保护现有属性，保持脚本可声明新全局变量；内部回调与令牌留在闭包中。
          const forbidDynamicCode = () => { throw new Error('Dynamic code execution is not allowed.'); };
          const constructors = [Function, Object.getPrototypeOf(async function(){}).constructor,
            Object.getPrototypeOf(function*(){}).constructor, Object.getPrototypeOf(async function*(){}).constructor];
          globalThis.eval = () => { throw new Error('eval is not available'); };
          for (const constructor of constructors) {
            const blocked = new Proxy(constructor, {apply:forbidDynamicCode,construct:forbidDynamicCode});
            Object.defineProperty(constructor.prototype, 'constructor', {value:blocked,writable:false,configurable:false});
            if (constructor === Function) globalThis.Function = blocked;
          }
          const protect = (object, seen = new Set()) => {
            if (object == null || !['object','function'].includes(typeof object) || seen.has(object)) return;
            seen.add(object);
            for (const key of Reflect.ownKeys(object)) {
              const descriptor = Object.getOwnPropertyDescriptor(object,key);
              if ('writable' in descriptor) descriptor.writable=false;
              descriptor.configurable=false;
              Object.defineProperty(object,key,descriptor);
              protect(descriptor.value,seen);
              protect(descriptor.get,seen);
              protect(descriptor.set,seen);
            }
          };
          Object.freeze(lx.EVENT_NAMES); Object.freeze(lx.utils.crypto); Object.freeze(lx.utils.buffer);
          Object.freeze(lx.utils); Object.freeze(lx.currentScriptInfo); Object.freeze(lx);
          protect(globalThis);
        })();
    """.trimIndent()
}
