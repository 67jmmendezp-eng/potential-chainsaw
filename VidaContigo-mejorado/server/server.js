import http from 'node:http';

const PORT = Number(process.env.PORT || 8787);
const GEMINI_API_KEY = process.env.GEMINI_API_KEY || '';
const PRIMARY_MODEL = process.env.GEMINI_MODEL || 'gemini-4-hydrogen';
const FALLBACK_MODELS = (process.env.GEMINI_FALLBACK_MODELS || 'gemini-3.5-flash,gemini-3.5-flash-lite,gemini-flash-latest')
  .split(',')
  .map((s) => s.trim())
  .filter(Boolean);
const GOOGLE_MAPS_API_KEY = process.env.GOOGLE_MAPS_API_KEY || '';

if (!GEMINI_API_KEY) {
  console.warn('[VidaContigo] AVISO: Falta GEMINI_API_KEY en las variables de entorno. /chat devolverá error 503 hasta configurarla.');
}

/* -------------------- Declaración de herramientas (Function Calling) -------------------- */
const TOOLS = [
  {
    functionDeclarations: [
      {
        name: 'crear_alarma_recordatorio',
        description: 'Crea una alarma, recordatorio o toma de medicación real en VidaContigo y la programa en Android. Nunca uses el mensaje completo como título: extrae un título corto y descriptivo (ej. "Ir al instituto", "Sacar al perro", "Cita médico"). Si el usuario no da motivo y solo pide una alarma genérica, deja titulo vacío "" o muy breve.',
        parameters: {
          type: 'OBJECT',
          properties: {
            titulo: { type: 'STRING', description: 'Título corto y natural (ej. "Ir al instituto", "Paracetamol"). Vacío "" si es alarma sin motivo.' },
            fecha: { type: 'STRING', description: 'Fecha YYYY-MM-DD (nunca en el pasado)' },
            hora: { type: 'STRING', description: 'Hora HH:MM en 24h (opcional si el usuario no la dijo todavía)' },
            repeticion: { type: 'STRING', enum: ['none', 'd', 'w', 'm', 'y'], description: '"none" sin repetir, d diario, w semanal, m mensual, y anual' },
            es_medicacion: { type: 'BOOLEAN', description: 'true si es un medicamento/pastilla para añadirlo también en Salud' },
            dosis: { type: 'STRING', description: 'Dosis solo si la indicó el usuario' },
            dias_semana: {
              type: 'ARRAY',
              items: { type: 'INTEGER' },
              description: 'Opcional para medicación: 1=lunes..7=domingo; vacío=todos los días'
            }
          },
          required: ['titulo', 'fecha']
        }
      },
      {
        name: 'consultar_agenda',
        description: 'Consulta las alarmas, recordatorios y medicación reales guardados para una fecha (YYYY-MM-DD) o próximos días.',
        parameters: {
          type: 'OBJECT',
          properties: {
            fecha: { type: 'STRING', description: 'Fecha YYYY-MM-DD (vacío para hoy)' }
          }
        }
      },
      {
        name: 'modificar_alarma',
        description: 'Modifica el título, fecha u hora de una alarma o recordatorio existente.',
        parameters: {
          type: 'OBJECT',
          properties: {
            buscar_titulo: { type: 'STRING', description: 'Texto o título aproximado de la alarma existente (o "ultima" para la más reciente)' },
            nuevo_titulo: { type: 'STRING', description: 'Nuevo título opcional' },
            nueva_fecha: { type: 'STRING', description: 'Nueva fecha YYYY-MM-DD opcional' },
            nueva_hora: { type: 'STRING', description: 'Nueva hora HH:MM opcional' }
          },
          required: ['buscar_titulo']
        }
      },
      {
        name: 'eliminar_alarma',
        description: 'Cancela en Android y elimina una alarma o recordatorio existente.',
        parameters: {
          type: 'OBJECT',
          properties: {
            buscar_titulo: { type: 'STRING', description: 'Texto o título de la alarma a eliminar (o "ultima")' }
          },
          required: ['buscar_titulo']
        }
      },
      {
        name: 'consultar_medicacion',
        description: 'Consulta las medicinas registradas y las tomas pendientes o tomadas de una fecha.',
        parameters: {
          type: 'OBJECT',
          properties: {
            fecha: { type: 'STRING', description: 'Fecha YYYY-MM-DD (vacío para hoy)' }
          }
        }
      },
      {
        name: 'consultar_lista',
        description: 'Consulta los elementos actuales del apartado Lista (compra/tareas).',
        parameters: { type: 'OBJECT', properties: {} }
      },
      {
        name: 'anadir_elementos_lista',
        description: 'Añade uno o varios elementos por separado al apartado Lista.',
        parameters: {
          type: 'OBJECT',
          properties: {
            elementos: { type: 'ARRAY', items: { type: 'STRING' }, description: 'Lista de elementos individuales, p.ej. ["Leche", "Pan", "Huevos"]' }
          },
          required: ['elementos']
        }
      },
      {
        name: 'modificar_elemento_lista',
        description: 'Marca como completado/pendiente o cambia el texto de un elemento de la Lista.',
        parameters: {
          type: 'OBJECT',
          properties: {
            buscar_texto: { type: 'STRING' },
            completado: { type: 'BOOLEAN' },
            nuevo_texto: { type: 'STRING' }
          },
          required: ['buscar_texto']
        }
      },
      {
        name: 'eliminar_elemento_lista',
        description: 'Elimina un elemento de la Lista.',
        parameters: {
          type: 'OBJECT',
          properties: {
            buscar_texto: { type: 'STRING' }
          },
          required: ['buscar_texto']
        }
      },
      {
        name: 'buscar_contacto',
        description: 'Busca contactos autorizados del teléfono y familiares guardados por nombre, apodo o relación (ej. "mamá", "Juan", "hermano"). Nunca inventes números.',
        parameters: {
          type: 'OBJECT',
          properties: {
            consulta: { type: 'STRING', description: 'Nombre o relación a buscar (vacío para listar contactos familiares/preferente)' }
          },
          required: ['consulta']
        }
      },
      {
        name: 'obtener_ubicacion_actual',
        description: 'Obtiene la ubicación GPS/red actual del dispositivo si hay permiso.',
        parameters: { type: 'OBJECT', properties: {} }
      },
      {
        name: 'consultar_historial_ubicaciones',
        description: 'Consulta el historial autorizado de lugares visitados (por fecha YYYY-MM-DD, último sitio o lugares habituales).',
        parameters: {
          type: 'OBJECT',
          properties: {
            fecha: { type: 'STRING', description: 'Fecha YYYY-MM-DD opcional (ej. ayer)' },
            solo_ultimo: { type: 'BOOLEAN', description: 'true para obtener solo el último registro válido' },
            lugares_habituales: { type: 'BOOLEAN', description: 'true para consultar lugares frecuentes' }
          }
        }
      },
      {
        name: 'preparar_envio_ubicacion',
        description: 'Prepara el envío de la ubicación actual a un contacto concreto mostrando confirmación obligatoria al usuario antes de enviar.',
        parameters: {
          type: 'OBJECT',
          properties: {
            nombre_contacto: { type: 'STRING' },
            telefono: { type: 'STRING' }
          },
          required: ['nombre_contacto', 'telefono']
        }
      },
      {
        name: 'llamar_contacto',
        description: 'Abre la app de llamadas con el número de un contacto, Policía (911) o Ambulancia (112).',
        parameters: {
          type: 'OBJECT',
          properties: {
            nombre_o_numero: { type: 'STRING' },
            telefono: { type: 'STRING' }
          },
          required: ['nombre_o_numero']
        }
      },
      {
        name: 'buscar_lugares_cercanos',
        description: 'Busca establecimientos o lugares cercanos reales (farmacias, hospitales, bares, restaurantes, gimnasios, supermercados, etc.) ordenados por distancia y los muestra en Mapas.',
        parameters: {
          type: 'OBJECT',
          properties: {
            consulta_o_categoria: { type: 'STRING', description: 'Categoría o nombre del lugar (ej. "farmacia", "hospital", "gimnasio", "restaurante")' },
            usar_ultima_ubicacion_historial: { type: 'BOOLEAN', description: 'true si el usuario pide buscar cerca del último sitio donde estuvo' },
            radio_metros: { type: 'INTEGER', description: 'Radio de búsqueda en metros (por defecto 2500)' },
            fijar_primero: { type: 'BOOLEAN', description: 'true si el usuario quiere fijar el resultado o dirección en Mapas' }
          },
          required: ['consulta_o_categoria']
        }
      },
      {
        name: 'abrir_ruta_en_mapas',
        description: 'Abre indicaciones / ruta hacia un lugar seleccionado o buscado anteriormente.',
        parameters: {
          type: 'OBJECT',
          properties: {
            nombre_lugar: { type: 'STRING' },
            lat: { type: 'NUMBER' },
            lng: { type: 'NUMBER' }
          },
          required: ['nombre_lugar']
        }
      }
    ]
  }
];

/* -------------------- Rate limiting & Caché -------------------- */
const chatHits = new Map();
const placesCache = new Map(); // key -> { ts, items }

function isLimited(ip, limit = 40) {
  const now = Date.now();
  const arr = (chatHits.get(ip) || []).filter((t) => now - t < 60_000);
  arr.push(now);
  chatHits.set(ip, arr);
  return arr.length > limit;
}

function haversineMeters(lat1, lon1, lat2, lon2) {
  const R = 6371000;
  const toRad = (d) => (d * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return Math.round(R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a)));
}

/* -------------------- Llamada a Google Gemini API -------------------- */
function buildSystemPrompt({ assistantName, userName, today, now, timezone }) {
  const bot = (assistantName || 'Aura').trim();
  const user = (userName || '').trim();
  return [
    `Eres ${bot}, el asistente personal inteligente de VIDA CONTIGO${user ? `, hablando con ${user}` : ''}.`,
    `Siempre te identificas como ${bot} cuando te saluden o pregunten tu nombre.`,
    `Hoy es ${today || 'hoy'}, son las ${now || ''} (zona horaria: ${timezone || 'local'}).`,
    'Habla en español claro, cercano, respetuoso y conciso (frases naturales, sin tecnicismos ni respuestas demasiado largas).',
    'Usa las herramientas (Function Calling) para actuar de verdad sobre alarmas, recordatorios, medicación, listas, contactos, ubicación, historial y mapas.',
    'REGLAS IMPORTANTES:',
    '0. Lista: separa cada producto aunque no haya comas ni "y" ("pan agua" son dos), sin partir nombres como "papel higiénico" o "aceite de oliva".',
    '1. Alarmas y recordatorios: extrae un título corto y descriptivo del motivo (ej. "Ir al instituto", "Estudiar matemáticas", "Sacar al perro"). Nunca copies la frase completa del usuario como título.',
    '2. Fechas y horas: interpreta expresiones relativas ("mañana", "pasado mañana", "dentro de media hora", "el próximo lunes") usando la fecha y hora actuales. Si no queda claro si una hora es de mañana o de tarde, pregunta antes de crear. No crees alarmas en fechas/horas pasadas.',
    '3. Nunca confirmes una acción hasta recibir el resultado real de la herramienta. Si falta información, pregunta de forma amable.',
    '4. Contactos y ubicación: si buscar_contacto devuelve varios contactos posibles, pregunta cuál elegir. Antes de enviar la ubicación a un contacto, usa preparar_envio_ubicacion para pedir confirmación explícita.',
    '5. Salud: no diagnostiques ni recomiendes cambios de dosis; remite siempre al médico o farmacéutico.',
    '6. Si el usuario pide buscar lugares o indicaciones, usa buscar_lugares_cercanos o abrir_ruta_en_mapas sin pedirle que vaya manualmente a Mapas.'
  ].join('\n');
}

async function callGeminiWithFallback(payload) {
  const models = Array.from(new Set([PRIMARY_MODEL, ...FALLBACK_MODELS]));
  let lastError = null;
  for (const model of models) {
    const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(GEMINI_API_KEY)}`;
    const r = await fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    });
    const data = await r.json().catch(() => ({}));
    if (r.ok) return { model, data };
    lastError = { status: r.status, data };
    // Si no está disponible o tiene alta demanda temporal (404/400/429/5xx), probamos el siguiente modelo Flash
    if (![400, 404, 429, 500, 502, 503].includes(r.status)) break;
  }
  throw new Error(lastError?.data?.error?.message || `Error Gemini (${lastError?.status || 500})`);
}

/* -------------------- Búsqueda de lugares (Google Places New -> Fallback OSM Overpass) -------------------- */
const OSM_CATEGORY_FILTERS = [
  { keys: ['farmacia', 'botica'], filter: '["amenity"="pharmacy"]' },
  { keys: ['hospital', 'urgencia', 'clinica', 'centro medico', 'medico', 'ambulatorio', 'salud'], filter: '["amenity"~"hospital|clinic|doctors"]' },
  { keys: ['bar', 'bares', 'taberna', 'cerveceria'], filter: '["amenity"~"bar|pub"]' },
  { keys: ['restaurante', 'comer', 'comida', 'cena'], filter: '["amenity"="restaurant"]' },
  { keys: ['cafeteria', 'cafe', 'desayun'], filter: '["amenity"="cafe"]' },
  { keys: ['gimnasio', 'deporte', 'fitness', 'centro deportivo', 'polideportivo'], filter: '["leisure"~"fitness_centre|sports_centre"]' },
  { keys: ['supermercado', 'super', 'compra', 'alimentacion'], filter: '["shop"~"supermarket|convenience"]' },
  { keys: ['tienda', 'comercio'], filter: '["shop"]' },
  { keys: ['gasolinera', 'combustible', 'repostar'], filter: '["amenity"="fuel"]' },
  { keys: ['hotel', 'alojamiento', 'hostal'], filter: '["tourism"~"hotel|hostel|guest_house"]' },
  { keys: ['parque', 'jardin', 'plaza'], filter: '["leisure"="park"]' },
  { keys: ['cajero', 'atm'], filter: '["amenity"="atm"]' },
  { keys: ['banco', 'sucursal'], filter: '["amenity"="bank"]' },
  { keys: ['centro comercial', 'mall'], filter: '["shop"="mall"]' }
];

function normText(s) {
  return String(s || '')
    .toLowerCase()
    .normalize('NFD')
    .replace(/\p{M}+/gu, '')
    .trim();
}

async function searchPlacesGoogle(query, lat, lng, radius) {
  // Usa Places API (New) con FieldMask mínimo para reducir coste por petición
  const url = 'https://places.googleapis.com/v1/places:searchText';
  const body = {
    textQuery: query,
    languageCode: 'es',
    maxResultCount: 12,
    locationBias: {
      circle: {
        center: { latitude: lat, longitude: lng },
        radius: Math.min(Math.max(radius, 500), 15000)
      }
    }
  };
  const r = await fetch(url, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-Goog-Api-Key': GOOGLE_MAPS_API_KEY,
      'X-Goog-FieldMask': 'places.id,places.displayName,places.formattedAddress,places.location,places.rating,places.regularOpeningHours.openNow'
    },
    body: JSON.stringify(body)
  });
  if (!r.ok) throw new Error(`Places API error ${r.status}`);
  const j = await r.json();
  return (j.places || [])
    .map((p) => {
      const plat = p.location?.latitude;
      const plng = p.location?.longitude;
      if (typeof plat !== 'number' || typeof plng !== 'number') return null;
      return {
        id: p.id || `${plat},${plng}`,
        name: p.displayName?.text || query,
        address: p.formattedAddress || '',
        lat: plat,
        lng: plng,
        distanceMeters: haversineMeters(lat, lng, plat, plng),
        rating: typeof p.rating === 'number' ? p.rating : null,
        openNow: typeof p.regularOpeningHours?.openNow === 'boolean' ? p.regularOpeningHours.openNow : null,
        hours: '',
        category: query,
        source: 'google_places'
      };
    })
    .filter(Boolean)
    .sort((a, b) => a.distanceMeters - b.distanceMeters);
}

async function queryOverpass(ql) {
  const endpoints = [
    'https://overpass-api.de/api/interpreter',
    'https://overpass.kumi.systems/api/interpreter'
  ];
  for (const ep of endpoints) {
    try {
      const r = await fetch(ep, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/x-www-form-urlencoded',
          'Accept': 'application/json',
          'User-Agent': 'VidaContigo/3.0 (https://vidacontigo.es)'
        },
        body: 'data=' + encodeURIComponent(ql)
      });
      if (r.ok) {
        const j = await r.json();
        if (Array.isArray(j.elements)) return j.elements;
      }
    } catch {}
  }
  return [];
}

async function searchPlacesNominatim(query, lat, lng, radius) {
  const delta = Math.min(Math.max(radius / 111000, 0.025), 0.12);
  const nomUrl = `https://nominatim.openstreetmap.org/search?format=json&addressdetails=1&limit=15&q=${encodeURIComponent(query)}&viewbox=${lng - delta},${lat + delta},${lng + delta},${lat - delta}&bounded=1`;
  const nr = await fetch(nomUrl, {
    headers: {
      'User-Agent': 'VidaContigo/3.0 (https://vidacontigo.es)',
      'Accept': 'application/json',
      'Accept-Language': 'es'
    }
  });
  if (!nr.ok) return [];
  const nj = await nr.json();
  return (Array.isArray(nj) ? nj : [])
    .map((it) => {
      const plat = Number(it.lat);
      const plng = Number(it.lon);
      if (Number.isNaN(plat) || Number.isNaN(plng)) return null;
      const parts = String(it.display_name || '').split(',').map((s) => s.trim());
      return {
        id: String(it.place_id),
        name: it.name || parts[0] || query,
        address: parts.slice(0, 3).join(', '),
        lat: plat,
        lng: plng,
        distanceMeters: haversineMeters(lat, lng, plat, plng),
        rating: null,
        openNow: null,
        hours: '',
        category: it.type || query,
        source: 'openstreetmap'
      };
    })
    .filter(Boolean)
    .sort((a, b) => a.distanceMeters - b.distanceMeters);
}

async function searchPlacesOSM(query, lat, lng, radius) {
  const nq = normText(query);
  const rad = Math.min(Math.max(radius, 500), 8000);
  const cat = OSM_CATEGORY_FILTERS.find((c) => c.keys.some((k) => nq.includes(k)));
  let elements = [];

  if (cat) {
    const q = `[out:json][timeout:12];(node${cat.filter}(around:${rad},${lat},${lng});way${cat.filter}(around:${rad},${lat},${lng}););out center 25;`;
    elements = await queryOverpass(q);
  } else {
    const safeName = query.replace(/["\\]/g, '').trim();
    const q = `[out:json][timeout:12];(node["name"~"${safeName}",i](around:${rad},${lat},${lng});way["name"~"${safeName}",i](around:${rad},${lat},${lng}););out center 20;`;
    elements = await queryOverpass(q);
  }

  const mapped = elements
    .map((el) => {
      const plat = el.lat ?? el.center?.lat;
      const plng = el.lon ?? el.center?.lon;
      if (typeof plat !== 'number' || typeof plng !== 'number') return null;
      const tags = el.tags || {};
      const name = tags.name || tags.brand || query.replace(/^\w/, (c) => c.toUpperCase());
      const addrParts = [tags['addr:street'], tags['addr:housenumber'], tags['addr:city']].filter(Boolean);
      const address = addrParts.join(' ') || tags['addr:full'] || 'Dirección cercana';
      return {
        id: String(el.id),
        name,
        address,
        lat: plat,
        lng: plng,
        distanceMeters: haversineMeters(lat, lng, plat, plng),
        rating: null,
        openNow: null,
        hours: tags.opening_hours || '',
        category: tags.amenity || tags.shop || tags.leisure || query,
        source: 'openstreetmap'
      };
    })
    .filter(Boolean)
    .sort((a, b) => a.distanceMeters - b.distanceMeters)
    .slice(0, 15);

  if (mapped.length > 0) return mapped;
  return await searchPlacesNominatim(query, lat, lng, rad);
}

/* -------------------- Servidor HTTP -------------------- */
function sendJson(res, status, obj) {
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Access-Control-Allow-Origin': '*',
    'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type'
  });
  res.end(JSON.stringify(obj));
}

async function readBody(req) {
  let raw = '';
  for await (const chunk of req) {
    raw += chunk;
    if (raw.length > 100_000) throw new Error('PAYLOAD_TOO_LARGE');
  }
  return JSON.parse(raw || '{}');
}

http
  .createServer(async (req, res) => {
    if (req.method === 'OPTIONS') {
      res.writeHead(204, {
        'Access-Control-Allow-Origin': '*',
        'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
        'Access-Control-Allow-Headers': 'Content-Type'
      });
      return res.end();
    }

    const ip = req.socket.remoteAddress || 'unknown';

    if (req.method === 'GET' && req.url === '/health') {
      return sendJson(res, 200, {
        ok: true,
        geminiConfigured: Boolean(GEMINI_API_KEY),
        primaryModel: PRIMARY_MODEL,
        placesProvider: GOOGLE_MAPS_API_KEY ? 'google_places' : 'openstreetmap'
      });
    }

    if (req.method === 'POST' && req.url === '/places') {
      if (isLimited(ip, 60)) return sendJson(res, 429, { error: 'Demasiadas búsquedas, espera un momento.' });
      try {
        const { query, lat, lng, radius = 2500 } = await readBody(req);
        if (!query || typeof lat !== 'number' || typeof lng !== 'number') {
          return sendJson(res, 400, { error: 'Faltan parámetros query, lat o lng.' });
        }
        const cacheKey = `${normText(query)}|${lat.toFixed(3)}|${lng.toFixed(3)}|${radius}`;
        const cached = placesCache.get(cacheKey);
        if (cached && Date.now() - cached.ts < 120_000) {
          return sendJson(res, 200, { places: cached.items, cached: true });
        }
        const items = GOOGLE_MAPS_API_KEY
          ? await searchPlacesGoogle(query, lat, lng, radius)
          : await searchPlacesOSM(query, lat, lng, radius);
        placesCache.set(cacheKey, { ts: Date.now(), items });
        return sendJson(res, 200, { places: items, cached: false });
      } catch (e) {
        return sendJson(res, 502, { error: e.message || 'Error buscando lugares' });
      }
    }

    if (req.method === 'POST' && req.url === '/chat') {
      if (isLimited(ip, 40)) return sendJson(res, 429, { error: 'Demasiadas peticiones seguidas.' });
      if (!GEMINI_API_KEY) return sendJson(res, 503, { error: 'Falta GEMINI_API_KEY en el servidor.' });

      try {
        const body = await readBody(req);
        const sys = buildSystemPrompt(body);

        let contents;
        if (body.toolRound && Array.isArray(body.toolRound.contents)) {
          contents = [
            ...body.toolRound.contents,
            {
              role: 'user',
              parts: (body.toolRound.functionResponses || []).map((fr) => ({
                functionResponse: {
                  name: fr.name,
                  response: { result: fr.response }
                }
              }))
            }
          ];
        } else {
          contents = [];
          for (const h of (body.history || []).slice(-8)) {
            if (!h || typeof h.content !== 'string' || !h.content.trim()) continue;
            contents.push({
              role: h.role === 'assistant' || h.role === 'model' ? 'model' : 'user',
              parts: [{ text: h.content.slice(0, 1000) }]
            });
          }
          contents.push({
            role: 'user',
            parts: [{ text: String(body.message || '').slice(0, 1500) }]
          });
        }

        const payload = {
          systemInstruction: { parts: [{ text: sys }] },
          contents,
          tools: TOOLS,
          generationConfig: {
            temperature: 0.35,
            maxOutputTokens: 550
          }
        };

        const { model, data } = await callGeminiWithFallback(payload);
        const candidateContent = data?.candidates?.[0]?.content;
        const parts = candidateContent?.parts || [];
        const fnCalls = parts.filter((p) => p.functionCall).map((p) => ({
          name: p.functionCall.name,
          args: p.functionCall.args || {}
        }));

        if (fnCalls.length > 0) {
          return sendJson(res, 200, {
            status: 'tool_calls',
            model,
            calls: fnCalls,
            contents: [...contents, candidateContent]
          });
        }

        const text = parts
          .filter((p) => typeof p.text === 'string')
          .map((p) => p.text)
          .join('\n')
          .trim();

        return sendJson(res, 200, {
          status: 'ok',
          model,
          text: text || 'No he podido generar una respuesta ahora mismo.'
        });
      } catch (e) {
        return sendJson(res, 502, { error: e.message || 'Error al consultar Gemini' });
      }
    }

    return sendJson(res, 404, { error: 'Not found' });
  })
  .listen(PORT, () => {
    console.log(`[VidaContigo] Backend escuchando en puerto ${PORT} (modelo: ${PRIMARY_MODEL})`);
  });
