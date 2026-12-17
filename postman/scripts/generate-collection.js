// Generates the Restaurant Review API Postman collection + local environment.
// Usage: node postman/scripts/generate-collection.js
const fs = require('fs');
const path = require('path');

const OUT_DIR = path.join(__dirname, '..');
const COLLECTION_FILE = path.join(OUT_DIR, 'Restaurant Review API.postman_collection.json');
const ENV_FILE = path.join(OUT_DIR, 'Restaurant Review API Local.postman_environment.json');

// ---------------------------------------------------------------- helpers
const J = (o) => JSON.stringify(o, null, 2);
const UUID_RE = '/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i';
const NIL_UUID = '00000000-0000-0000-0000-000000000000';

const test = (name, lines) => [
  'pm.test(' + JSON.stringify(name) + ', function () {',
  ...lines.map((l) => '    ' + l),
  '});'
];
const status = (code) => 'pm.response.to.have.status(' + code + ');';
const oneOf = (codes) => 'pm.expect(pm.response.code).to.be.oneOf([' + codes.join(', ') + ']);';
const PROBLEM = [
  'var p = pm.response.json();',
  "pm.expect(p).to.have.property('detail');",
  'pm.expect(JSON.stringify(p)).to.not.match(/Exception|\\bat com\\.|SQLException|passwordHash/i);'
];
const expectStatus = (code, title, extra) => test(title, [status(code), ...(extra || [])]);
const expectProblem = (code, title, extra) => expectStatus(code, title, [...PROBLEM, ...(extra || [])]);
const expectEmpty401or403 = (title) => test(title, [oneOf([401, 403])]);

const TRACK = [
  'function track(id, who) {',
  "    var l = JSON.parse(pm.environment.get('cleanupIds') || '[]');",
  '    l.push({ id: id, who: who });',
  "    pm.environment.set('cleanupIds', JSON.stringify(l));",
  '}'
];

const JWT_HELPER = [
  'function b64u(s) { return CryptoJS.enc.Base64.stringify(CryptoJS.enc.Utf8.parse(s)).replace(/=+$/, "").replace(/\\+/g, "-").replace(/\\//g, "_"); }',
  'function sigB64u(data, secretB64) { return CryptoJS.enc.Base64.stringify(CryptoJS.HmacSHA256(data, CryptoJS.enc.Base64.parse(secretB64))).replace(/=+$/, "").replace(/\\+/g, "-").replace(/\\//g, "_"); }',
  'function jwt(claims, secretB64) {',
  '    var h = b64u(JSON.stringify({ alg: "HS256", typ: "JWT" }));',
  '    var p = b64u(JSON.stringify(claims));',
  '    return h + "." + p + "." + sigB64u(h + "." + p, secretB64);',
  '}',
  'var NOW = Math.floor(Date.now() / 1000);',
  'var WRONG_SECRET = "QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVowMTIzNDU2Nzg5MDEyMzQ1Njc4OQ==";'
];

function req(name, o) {
  const headers = [];
  if (o.body !== undefined) headers.push({ key: 'Content-Type', value: 'application/json' });
  if (o.auth) headers.push({ key: 'Authorization', value: 'Bearer {{' + o.auth + '}}' });
  (o.headers || []).forEach((h) => headers.push(h));
  const event = [];
  if (o.pre) event.push({ listen: 'prerequest', script: { type: 'text/javascript', exec: o.pre } });
  if (o.tests) event.push({ listen: 'test', script: { type: 'text/javascript', exec: o.tests } });
  const request = { method: o.method || 'GET', header: headers, url: '{{baseUrl}}' + o.url };
  if (o.body !== undefined) {
    request.body = {
      mode: 'raw',
      raw: typeof o.body === 'string' ? o.body : J(o.body),
      options: { raw: { language: 'json' } }
    };
  }
  if (o.description) request.description = o.description;
  return { name, event, request, response: [] };
}
const folder = (name, item, description) => ({ name, description, item });

// request bodies
const reg = (o) => J(Object.assign({ email: 'edge-{{$guid}}@example.com', password: '{{testPassword}}', role: 'OWNER' }, o));
const login = (o) => J(Object.assign({ email: '{{reviewerEmail}}', password: '{{testPassword}}' }, o));
const rb = (o) => J(Object.assign({
  title: 'Temp {{runId}}',
  previewImageUrl: 'https://example.com/img/temp.jpg',
  description: 'A restaurant created by the Postman test suite.',
  latitude: 52.52,
  longitude: 13.405
}, o));
const rv = (o) => J(Object.assign({ restaurantId: '{{restaurantAlphaId}}', reviewText: 'Great food and friendly staff.', rating: 5 }, o));

const upperPre = ["pm.variables.set('upperOwnerEmail', String(pm.environment.get('ownerEmail')).toUpperCase());"];

// ---------------------------------------------------------------- 00 health
const f00 = folder('00 - Health and docs', [
  req('Health check', {
    url: '/actuator/health',
    pre: [
      "pm.environment.set('runId', Date.now().toString(36) + Math.random().toString(36).slice(2, 5));",
      "pm.environment.set('cleanupIds', '[]');",
      "pm.environment.set('limitSetupError', '');",
      "pm.environment.set('cleanupError', '');"
    ],
    tests: [
      ...expectStatus(200, 'Service is UP', ["pm.expect(pm.response.json().status).to.eql('UP');"]),
      ...test('Response carries a correlation ID', ["pm.expect(pm.response.headers.has('X-Correlation-ID')).to.be.true;"])
    ]
  }),
  req('OpenAPI document is public', {
    url: '/v3/api-docs',
    tests: expectStatus(200, 'OpenAPI document lists the main paths', [
      'var paths = Object.keys(pm.response.json().paths);',
      "pm.expect(paths).to.include('/api/v1/auth/register');",
      "pm.expect(paths).to.include('/api/v1/auth/login');",
      "pm.expect(paths).to.include('/api/v1/restaurants');",
      "pm.expect(paths).to.include('/api/v1/reviews');"
    ])
  }),
  req('Unknown route is denied', {
    url: '/api/v1/does-not-exist',
    tests: expectEmpty401or403('Unmapped paths are never served (401/403)')
  })
]);

// ---------------------------------------------------------------- 01 sign up
const signup = (name, who, role) => req(name, {
  method: 'POST',
  url: '/api/v1/auth/register',
  body: J({ email: who + '-{{runId}}@example.com', password: '{{testPassword}}', role }),
  tests: expectStatus(201, name + ' - account created', [
    'var a = pm.response.json();',
    'pm.expect(a.id).to.match(' + UUID_RE + ');',
    "pm.expect(a.email).to.eql('" + who + "-' + pm.environment.get('runId') + '@example.com');",
    "pm.expect(a.role).to.eql('" + role + "');",
    "pm.expect(a).to.have.property('createdAt');",
    "pm.expect(a).to.not.have.property('password');",
    "pm.expect(a).to.not.have.property('passwordHash');",
    "pm.environment.set('" + who + "Email', a.email);",
    "pm.environment.set('" + who + "Id', a.id);"
  ])
});

const longEmail = 'a'.repeat(250) + '@x.io';
const f01 = folder('01 - Auth: sign up', [
  folder('Happy path', [
    signup('Sign up owner', 'owner', 'OWNER'),
    signup('Sign up second owner', 'owner2', 'OWNER'),
    signup('Sign up reviewer', 'reviewer', 'REVIEWER'),
    signup('Sign up second reviewer', 'reviewer2', 'REVIEWER'),
    req('Email is stored lower-cased', {
      method: 'POST', url: '/api/v1/auth/register',
      body: reg({ email: 'UPPER-{{runId}}@EXAMPLE.COM', role: 'REVIEWER' }),
      tests: expectStatus(201, 'Returned email is normalized to lower case', [
        "pm.expect(pm.response.json().email).to.eql('upper-' + pm.environment.get('runId') + '@example.com');"
      ])
    }),
    req('Password at minimum length (4) is accepted', {
      method: 'POST', url: '/api/v1/auth/register',
      body: reg({ email: 'minpwd-{{runId}}@example.com', password: 'Ab1!', role: 'REVIEWER' }),
      tests: expectStatus(201, 'Minimum-length password accepted', ["pm.environment.set('minPwdEmail', pm.response.json().email);"])
    }),
    req('Password at maximum length (72) is accepted', {
      method: 'POST', url: '/api/v1/auth/register',
      body: reg({ email: 'maxpwd-{{runId}}@example.com', password: 'A'.repeat(72), role: 'REVIEWER' }),
      tests: expectStatus(201, '72-character password accepted', ["pm.environment.set('maxPwdEmail', pm.response.json().email);"])
    })
  ]),
  folder('Validation and edge cases', [
    req('Duplicate email returns 409', {
      method: 'POST', url: '/api/v1/auth/register',
      body: reg({ email: '{{ownerEmail}}', role: 'REVIEWER' }),
      tests: expectProblem(409, 'Duplicate email rejected with 409')
    }),
    req('Duplicate email in different case returns 409', {
      method: 'POST', url: '/api/v1/auth/register', pre: upperPre,
      body: reg({ email: '{{upperOwnerEmail}}', role: 'REVIEWER' }),
      tests: expectProblem(409, 'Email uniqueness is case-insensitive')
    }),
    req('Missing email', { method: 'POST', url: '/api/v1/auth/register', body: reg({ email: undefined }), tests: expectProblem(400, 'Missing email returns 400') }),
    req('Malformed email', { method: 'POST', url: '/api/v1/auth/register', body: reg({ email: 'not-an-email' }), tests: expectProblem(400, 'Malformed email returns 400') }),
    req('Blank email', { method: 'POST', url: '/api/v1/auth/register', body: reg({ email: '   ' }), tests: expectProblem(400, 'Blank email returns 400') }),
    req('Email longer than 254 chars', { method: 'POST', url: '/api/v1/auth/register', body: reg({ email: longEmail }), tests: expectProblem(400, 'Over-long email returns 400') }),
    req('Missing password', { method: 'POST', url: '/api/v1/auth/register', body: reg({ password: undefined }), tests: expectProblem(400, 'Missing password returns 400') }),
    req('Password shorter than 4 chars', { method: 'POST', url: '/api/v1/auth/register', body: reg({ password: 'Ab1' }), tests: expectProblem(400, '3-character password returns 400') }),
    req('Password longer than 72 chars', { method: 'POST', url: '/api/v1/auth/register', body: reg({ password: 'A'.repeat(73) }), tests: expectProblem(400, '73-character password returns 400') }),
    req('Multi-byte password over 72 bytes', {
      method: 'POST', url: '/api/v1/auth/register', body: reg({ password: '\u00e9'.repeat(40) }),
      tests: expectProblem(400, '40 chars / 80 UTF-8 bytes is rejected (BCrypt 72-byte limit)')
    }),
    req('Missing role', { method: 'POST', url: '/api/v1/auth/register', body: reg({ role: undefined }), tests: expectProblem(400, 'Missing role returns 400') }),
    req('Unknown role ADMIN', { method: 'POST', url: '/api/v1/auth/register', body: reg({ role: 'ADMIN' }), tests: expectStatus(400, 'ADMIN role cannot be self-assigned') }),
    req('Lowercase role', { method: 'POST', url: '/api/v1/auth/register', body: reg({ role: 'owner' }), tests: expectStatus(400, 'Role values are case-sensitive') }),
    req('Malformed JSON', { method: 'POST', url: '/api/v1/auth/register', body: '{ "email": ', tests: expectStatus(400, 'Malformed JSON returns 400') }),
    req('Empty object', { method: 'POST', url: '/api/v1/auth/register', body: '{}', tests: expectProblem(400, 'Empty object returns 400') }),
    req('Mass-assigned fields are ignored', {
      method: 'POST', url: '/api/v1/auth/register',
      body: J({ id: NIL_UUID, email: 'mass-{{runId}}@example.com', password: '{{testPassword}}', role: 'REVIEWER', passwordHash: 'x' }),
      tests: test('Client-supplied id/passwordHash are not honored or leaked', [
        oneOf([201, 400]),
        'if (pm.response.code === 201) {',
        '    var a = pm.response.json();',
        "    pm.expect(a.id).to.not.eql('" + NIL_UUID + "');",
        "    pm.expect(a).to.not.have.property('passwordHash');",
        "    pm.expect(a).to.not.have.property('password');",
        '}'
      ])
    })
  ])
]);

// ---------------------------------------------------------------- 02 login
const loginReq = (name, who, role) => req(name, {
  method: 'POST', url: '/api/v1/auth/login',
  body: login({ email: '{{' + who + 'Email}}' }),
  tests: expectStatus(200, name + ' - token issued', [
    'var r = pm.response.json();',
    "pm.expect(r.tokenType).to.eql('Bearer');",
    'pm.expect(r.expiresIn).to.eql(3600);',
    "pm.expect(r.user.role).to.eql('" + role + "');",
    "pm.expect(r.user.id).to.eql(pm.environment.get('" + who + "Id'));",
    "pm.expect(r.accessToken.split('.')).to.have.lengthOf(3);",
    "pm.expect(r).to.not.have.property('password');",
    "pm.expect(r.user).to.not.have.property('passwordHash');",
    "var payload = JSON.parse(CryptoJS.enc.Utf8.stringify(CryptoJS.enc.Base64.parse(r.accessToken.split('.')[1].replace(/-/g, '+').replace(/_/g, '/'))));",
    "pm.expect(payload.sub).to.eql(r.user.id);",
    "pm.expect(payload.roles).to.eql(['" + role + "']);",
    'pm.expect(payload.exp - payload.iat).to.eql(3600);',
    "pm.environment.set('" + who + "Token', r.accessToken);"
  ])
});

const f02 = folder('02 - Auth: login', [
  folder('Happy path', [
    loginReq('Login owner', 'owner', 'OWNER'),
    loginReq('Login second owner', 'owner2', 'OWNER'),
    loginReq('Login reviewer', 'reviewer', 'REVIEWER'),
    loginReq('Login second reviewer', 'reviewer2', 'REVIEWER'),
    req('Login is case-insensitive on email', {
      method: 'POST', url: '/api/v1/auth/login', pre: upperPre,
      body: login({ email: '{{upperOwnerEmail}}' }),
      tests: expectStatus(200, 'Upper-cased email still logs in', ["pm.expect(pm.response.json()).to.have.property('accessToken');"])
    }),
    req('Login with minimum-length password', {
      method: 'POST', url: '/api/v1/auth/login', body: login({ email: '{{minPwdEmail}}', password: 'Ab1!' }),
      tests: expectStatus(200, '4-character password can log in')
    }),
    req('Login with 72-character password', {
      method: 'POST', url: '/api/v1/auth/login', body: login({ email: '{{maxPwdEmail}}', password: 'A'.repeat(72) }),
      tests: expectStatus(200, '72-character password can log in')
    })
  ]),
  folder('Failures and edge cases', [
    req('Wrong password', { method: 'POST', url: '/api/v1/auth/login', body: login({ email: '{{ownerEmail}}', password: 'DefinitelyWrong456!' }),
      tests: expectProblem(401, 'Wrong password returns 401', ["pm.expect(pm.response.json().detail).to.eql('Email or password is incorrect.');"]) }),
    req('Unknown email', { method: 'POST', url: '/api/v1/auth/login', body: login({ email: 'nobody-{{$guid}}@example.com' }),
      tests: expectProblem(401, 'Unknown email gives the same 401 message (no user enumeration)', ["pm.expect(pm.response.json().detail).to.eql('Email or password is incorrect.');"]) }),
    req('Missing password', { method: 'POST', url: '/api/v1/auth/login', body: login({ password: undefined }), tests: expectProblem(400, 'Missing password returns 400') }),
    req('Missing email', { method: 'POST', url: '/api/v1/auth/login', body: login({ email: undefined }), tests: expectProblem(400, 'Missing email returns 400') }),
    req('Malformed email', { method: 'POST', url: '/api/v1/auth/login', body: login({ email: 'bad' }), tests: expectProblem(400, 'Malformed email returns 400') }),
    req('Password shorter than 4 chars', { method: 'POST', url: '/api/v1/auth/login', body: login({ password: 'abc' }), tests: expectProblem(400, 'Short password returns 400') }),
    req('Multi-byte password over 72 bytes', { method: 'POST', url: '/api/v1/auth/login', body: login({ password: '\u00e9'.repeat(40) }), tests: expectProblem(401, 'Over-72-byte password returns 401') }),
    req('Empty body', { method: 'POST', url: '/api/v1/auth/login', body: '{}', tests: expectProblem(400, 'Empty object returns 400') }),
    req('SQL injection attempt', { method: 'POST', url: '/api/v1/auth/login', body: J({ email: "' OR 1=1 --@example.com", password: "' OR '1'='1' --" }),
      tests: test('Injection payload never authenticates', [oneOf([400, 401]), "pm.expect(pm.response.text()).to.not.include('accessToken');"]) }),
    req('GET on login is not allowed', { url: '/api/v1/auth/login', tests: expectEmpty401or403('GET /auth/login is not served') })
  ])
]);

// ---------------------------------------------------------------- 03 authorization
const bearerHeader = (v) => [{ key: 'Authorization', value: 'Bearer ' + v }];
const skipIfNoSecret = (inner) => [
  "if (!pm.variables.get('forgedToken')) {",
  "    pm.test.skip('Set jwtSecretBase64 (same as JWT_SECRET_BASE64) to run this test');",
  '} else {',
  ...inner.map((l) => '    ' + l),
  '}'
];
const needSecret = (claimsExpr) => [
  ...JWT_HELPER,
  "var secret = pm.environment.get('jwtSecretBase64');",
  'if (secret) {',
  "    var iss = pm.environment.get('jwtIssuer') || 'restaurant-review-api';",
  "    pm.variables.set('forgedToken', jwt(" + claimsExpr + ', secret));',
  '} else { pm.variables.set("forgedToken", ""); }'
];
const goodClaims = (idVar, role, extra) =>
  '{ iss: iss, sub: pm.environment.get("' + idVar + '"), roles: ["' + role + '"], iat: NOW, exp: NOW + 3600' + (extra || '') + ' }';

const f03 = folder('03 - Authorization and tokens', [
  folder('Anonymous access', [
    req('No token: recently viewed', { url: '/api/v1/me/recently-viewed', tests: expectStatus(401, 'Missing token returns 401') }),
    req('No token: create review', { method: 'POST', url: '/api/v1/reviews', body: rv(), tests: expectStatus(401, 'Missing token returns 401') }),
    req('No token: create restaurant', { method: 'POST', url: '/api/v1/restaurants', body: rb(), tests: expectStatus(401, 'Missing token returns 401') }),
    req('No token: update restaurant', { method: 'PUT', url: '/api/v1/restaurants/' + NIL_UUID, body: rb(), tests: expectStatus(401, 'Missing token returns 401') }),
    req('No token: delete restaurant', { method: 'DELETE', url: '/api/v1/restaurants/' + NIL_UUID, tests: expectStatus(401, 'Missing token returns 401') }),
    req('No token: record view', { method: 'POST', url: '/api/v1/restaurants/' + NIL_UUID + '/views', tests: expectStatus(401, 'Missing token returns 401') }),
    req('Public: restaurant listing needs no token', { url: '/api/v1/restaurants?size=1', tests: expectStatus(200, 'Listing is public') }),
    req('Public: review listing needs no token', { url: '/api/v1/reviews?size=1', tests: expectStatus(200, 'Review listing is public') })
  ]),
  folder('Invalid tokens', [
    req('Garbage bearer token', { url: '/api/v1/me/recently-viewed', headers: bearerHeader('not.a.jwt'), tests: expectStatus(401, 'Garbage token returns 401') }),
    req('Basic auth instead of Bearer', { url: '/api/v1/me/recently-viewed', headers: [{ key: 'Authorization', value: 'Basic YWJjOmRlZg==' }], tests: expectStatus(401, 'Basic scheme returns 401') }),
    req('Token signed with the wrong secret', {
      url: '/api/v1/me/recently-viewed', headers: bearerHeader('{{forgedToken}}'),
      pre: [...JWT_HELPER, 'pm.variables.set("forgedToken", jwt({ iss: pm.environment.get("jwtIssuer") || "restaurant-review-api", sub: pm.environment.get("reviewerId"), roles: ["REVIEWER"], iat: NOW, exp: NOW + 3600 }, WRONG_SECRET));'],
      tests: expectStatus(401, 'Forged signature is rejected')
    }),
    req('Token with alg none', {
      url: '/api/v1/me/recently-viewed', headers: bearerHeader('{{forgedToken}}'),
      pre: [...JWT_HELPER, 'pm.variables.set("forgedToken", b64u(JSON.stringify({ alg: "none", typ: "JWT" })) + "." + b64u(JSON.stringify({ sub: pm.environment.get("reviewerId"), roles: ["REVIEWER"], iat: NOW, exp: NOW + 3600 })) + ".");'],
      tests: expectStatus(401, 'Unsigned token is rejected')
    }),
    req('Privilege escalation by editing token payload', {
      method: 'POST', url: '/api/v1/restaurants', body: rb({ title: 'Escalation {{runId}}' }), headers: bearerHeader('{{forgedToken}}'),
      pre: [
        ...JWT_HELPER,
        'var parts = pm.environment.get("reviewerToken").split(".");',
        'var payload = JSON.parse(CryptoJS.enc.Utf8.stringify(CryptoJS.enc.Base64.parse(parts[1].replace(/-/g, "+").replace(/_/g, "/"))));',
        'payload.roles = ["OWNER"];',
        'pm.variables.set("forgedToken", parts[0] + "." + b64u(JSON.stringify(payload)) + "." + parts[2]);'
      ],
      tests: expectStatus(401, 'Reviewer token edited to OWNER is rejected (signature mismatch)')
    })
  ], 'The next requests need jwtSecretBase64 in the environment (same value as JWT_SECRET_BASE64 of the running API). They are skipped otherwise.'),
  folder('Tokens signed with the real secret', [
    req('Control: correctly signed token is accepted', {
      url: '/api/v1/me/recently-viewed', headers: bearerHeader('{{forgedToken}}'),
      pre: needSecret(goodClaims('reviewerId', 'REVIEWER')),
      tests: skipIfNoSecret(expectStatus(200, 'Secret is correct: forged-but-valid token is accepted'))
    }),
    req('Expired token', {
      url: '/api/v1/me/recently-viewed', headers: bearerHeader('{{forgedToken}}'),
      pre: needSecret('{ iss: iss, sub: pm.environment.get("reviewerId"), roles: ["REVIEWER"], iat: NOW - 7200, exp: NOW - 3600 }'),
      tests: skipIfNoSecret(expectStatus(401, 'Expired token returns 401'))
    }),
    req('Wrong issuer', {
      url: '/api/v1/me/recently-viewed', headers: bearerHeader('{{forgedToken}}'),
      pre: needSecret('{ iss: "someone-else", sub: pm.environment.get("reviewerId"), roles: ["REVIEWER"], iat: NOW, exp: NOW + 3600 }'),
      tests: skipIfNoSecret(expectStatus(401, 'Token from another issuer returns 401'))
    }),
    req('Valid token for an account that does not exist', {
      method: 'POST', url: '/api/v1/restaurants', body: rb({ title: 'Ghost {{runId}}' }), headers: bearerHeader('{{forgedToken}}'),
      pre: needSecret('{ iss: iss, sub: "' + NIL_UUID + '", roles: ["OWNER"], iat: NOW, exp: NOW + 3600 }'),
      tests: skipIfNoSecret(expectStatus(404, 'Unknown account cannot create restaurants', [...PROBLEM]))
    })
  ]),
  folder('Role matrix', [
    req('Owner cannot read recently viewed', { url: '/api/v1/me/recently-viewed', auth: 'ownerToken', tests: expectStatus(403, 'Owner gets 403') }),
    req('Owner cannot record a view', { method: 'POST', url: '/api/v1/restaurants/' + NIL_UUID + '/views', auth: 'ownerToken', tests: expectStatus(403, 'Owner gets 403') }),
    req('Owner cannot create a review', { method: 'POST', url: '/api/v1/reviews', body: rv(), auth: 'ownerToken', tests: expectStatus(403, 'Owner gets 403') }),
    req('Reviewer cannot create a restaurant', { method: 'POST', url: '/api/v1/restaurants', body: rb(), auth: 'reviewerToken', tests: expectStatus(403, 'Reviewer gets 403') }),
    req('Reviewer cannot update a restaurant', { method: 'PUT', url: '/api/v1/restaurants/' + NIL_UUID, body: rb(), auth: 'reviewerToken', tests: expectStatus(403, 'Reviewer gets 403') }),
    req('Reviewer cannot delete a restaurant', { method: 'DELETE', url: '/api/v1/restaurants/' + NIL_UUID, auth: 'reviewerToken', tests: expectStatus(403, 'Reviewer gets 403') })
  ])
]);

// ---------------------------------------------------------------- 04 restaurant setup
const restaurantShape = [
  'var r = pm.response.json();',
  'pm.expect(r.id).to.match(' + UUID_RE + ');',
  "pm.expect(r).to.include.keys(['title', 'previewImageUrl', 'latitude', 'longitude', 'description', 'createdAt', 'updatedAt', 'averageRating', 'reviewCount']);"
];
const setupRestaurant = (name, who, varName, body, lat, lon) => req(name, {
  method: 'POST', url: '/api/v1/restaurants', auth: who + 'Token', body,
  pre: [],
  tests: [
    ...TRACK,
    ...expectStatus(201, name + ' - created', [
      ...restaurantShape,
      'pm.expect(r.latitude).to.eql(' + lat + ');',
      'pm.expect(r.longitude).to.eql(' + lon + ');',
      'pm.expect(r.averageRating).to.eql(null);',
      'pm.expect(r.reviewCount).to.eql(0);',
      "pm.environment.set('" + varName + "', r.id);",
      "track(r.id, '" + who + "');"
    ])
  ]
});
const f04 = folder('04 - Restaurant setup (owners)', [
  setupRestaurant('Create Alpha Bistro (Berlin, owner)', 'owner', 'restaurantAlphaId',
    rb({ title: 'Alpha Bistro {{runId}}', latitude: 52.5219, longitude: 13.4132 }), 52.5219, 13.4132),
  setupRestaurant('Create Beta Table (Berlin, owner)', 'owner', 'restaurantBetaId',
    rb({ title: 'Beta Table {{runId}}', latitude: 52.4989, longitude: 13.403 }), 52.4989, 13.403),
  setupRestaurant('Create Gamma Harbor Grill (Hamburg, owner)', 'owner', 'restaurantGammaId',
    rb({ title: 'Gamma Harbor Grill {{runId}}', latitude: 53.5511, longitude: 9.9937 }), 53.5511, 9.9937),
  setupRestaurant('Create Delta 50%_Deal (Berlin centre, owner)', 'owner', 'restaurantDeltaId',
    rb({ title: 'Delta 50%_Deal {{runId}}', latitude: 52.52, longitude: 13.405 }), 52.52, 13.405),
  setupRestaurant('Create Epsilon Cafe (Paris, second owner)', 'owner2', 'restaurantEpsilonId',
    rb({ title: 'Epsilon Cafe {{runId}}', latitude: 48.8566, longitude: 2.3522 }), 48.8566, 2.3522)
], 'Creates five restaurants with a run-specific title suffix. Every listing test filters on {{runId}} so existing data does not interfere.');

// ---------------------------------------------------------------- 05 listing
const listShape = [
  'var b = pm.response.json();',
  "pm.expect(b).to.include.keys(['content', 'page', 'size', 'totalElements', 'totalPages', 'first', 'last']);",
  'pm.expect(b.content).to.be.an("array");'
];
const titlesOf = 'var titles = pm.response.json().content.map(function (r) { return r.title; });';
const hasTitle = (s) => 'pm.expect(titles.some(function (t) { return t.indexOf(' + JSON.stringify(s) + ') !== -1; }), ' + JSON.stringify(s) + ' + " expected").to.be.true;';
const lacksTitle = (s) => 'pm.expect(titles.some(function (t) { return t.indexOf(' + JSON.stringify(s) + ') !== -1; }), ' + JSON.stringify(s) + ' + " not expected").to.be.false;';
const C = 'latitude=52.52&longitude=13.405';
const q = (u, name, tests) => req(name, { url: u, tests });
const bad = (u, name) => req(name, { url: u, tests: expectProblem(400, name + ' returns 400') });

const f05 = folder('05 - Restaurant listing (public)', [
  folder('Pagination', [
    q('/api/v1/restaurants?title={{runId}}&size=2', 'First page of 2', expectStatus(200, 'Page 0 has 2 of 5 restaurants', [
      ...listShape,
      'pm.expect(b.content).to.have.lengthOf(2);',
      'pm.expect(b.totalElements).to.eql(5);',
      'pm.expect(b.totalPages).to.eql(3);',
      'pm.expect(b.page).to.eql(0);',
      'pm.expect(b.size).to.eql(2);',
      'pm.expect(b.first).to.be.true;',
      'pm.expect(b.last).to.be.false;',
      "pm.expect(b.content[0].title, 'newest first').to.include('Epsilon');",
      "pm.environment.set('page0Ids', JSON.stringify(b.content.map(function (r) { return r.id; })));"
    ])),
    q('/api/v1/restaurants?title={{runId}}&size=2&page=1', 'Second page does not repeat page 1', expectStatus(200, 'No overlap between pages', [
      ...listShape,
      'pm.expect(b.content).to.have.lengthOf(2);',
      "var seen = JSON.parse(pm.environment.get('page0Ids'));",
      'b.content.forEach(function (r) { pm.expect(seen).to.not.include(r.id); });'
    ])),
    q('/api/v1/restaurants?title={{runId}}&size=2&page=2', 'Last page', expectStatus(200, 'Last page has the remaining item', [
      ...listShape, 'pm.expect(b.content).to.have.lengthOf(1);', 'pm.expect(b.last).to.be.true;'
    ])),
    q('/api/v1/restaurants?title={{runId}}&size=2&page=99', 'Page beyond the end', expectStatus(200, 'Out-of-range page is empty, not an error', [
      ...listShape, 'pm.expect(b.content).to.have.lengthOf(0);', 'pm.expect(b.totalElements).to.eql(5);'
    ])),
    q('/api/v1/restaurants', 'Defaults', expectStatus(200, 'Defaults are page 0 and size 20', [
      ...listShape, 'pm.expect(b.page).to.eql(0);', 'pm.expect(b.size).to.eql(20);', 'pm.expect(b.content.length).to.be.at.most(20);'
    ])),
    q('/api/v1/restaurants?size=100', 'Maximum page size 100', expectStatus(200, 'size=100 is allowed', [...listShape, 'pm.expect(b.size).to.eql(100);'])),
    q('/api/v1/restaurants?size=1', 'Minimum page size 1', expectStatus(200, 'size=1 is allowed', [...listShape, 'pm.expect(b.content.length).to.be.at.most(1);'])),
    bad('/api/v1/restaurants?size=101', 'size above 100'),
    bad('/api/v1/restaurants?size=0', 'size of 0'),
    bad('/api/v1/restaurants?size=-5', 'negative size'),
    bad('/api/v1/restaurants?page=-1', 'negative page'),
    req('Non-numeric page', { url: '/api/v1/restaurants?page=abc', tests: expectStatus(400, 'page=abc returns 400') }),
    req('Non-numeric size', { url: '/api/v1/restaurants?size=abc', tests: expectStatus(400, 'size=abc returns 400') })
  ]),
  folder('Title filter', [
    q('/api/v1/restaurants?title=alpha%20bistro%20{{runId}}', 'Case-insensitive match', expectStatus(200, 'Lower-case query matches', [titlesOf, 'pm.expect(titles).to.have.lengthOf(1);', hasTitle('Alpha Bistro')])),
    q('/api/v1/restaurants?title=ALPHA%20BISTRO%20{{runId}}', 'Upper-case query', expectStatus(200, 'Upper-case query matches', [titlesOf, hasTitle('Alpha Bistro')])),
    q('/api/v1/restaurants?title=lpha%20Bist', 'Partial match in the middle', expectStatus(200, 'Substring matches', [titlesOf, hasTitle('Alpha Bistro')])),
    q('/api/v1/restaurants?title=%20alpha%20bistro%20{{runId}}%20', 'Surrounding whitespace is trimmed', expectStatus(200, 'Padded query still matches', [titlesOf, hasTitle('Alpha Bistro')])),
    q('/api/v1/restaurants?title={{runId}}', 'Common run id', expectStatus(200, 'All five restaurants match', ['pm.expect(pm.response.json().totalElements).to.eql(5);'])),
    q('/api/v1/restaurants?title=no-such-restaurant-{{runId}}-zzz', 'No match', expectStatus(200, 'Empty page when nothing matches', [...listShape, 'pm.expect(b.content).to.have.lengthOf(0);', 'pm.expect(b.totalElements).to.eql(0);'])),
    q('/api/v1/restaurants?title=%20%20&size=5', 'Blank title is ignored', expectStatus(200, 'Blank title behaves like no filter', [...listShape])),
    q('/api/v1/restaurants?title=%25', 'Literal percent sign', expectStatus(200, '% is a literal, not a wildcard', [
      titlesOf, hasTitle('Delta 50%_Deal'),
      'titles.forEach(function (t) { pm.expect(t).to.include("%"); });'
    ])),
    q('/api/v1/restaurants?title=_', 'Literal underscore', expectStatus(200, '_ is a literal, not a wildcard', [
      titlesOf, hasTitle('Delta 50%_Deal'),
      'titles.forEach(function (t) { pm.expect(t).to.include("_"); });'
    ])),
    q('/api/v1/restaurants?title=%27%20OR%201%3D1%20--', 'SQL injection in title', expectStatus(200, 'Injection string is just a non-matching title', [...listShape, 'pm.expect(b.content).to.have.lengthOf(0);']))
  ]),
  folder('Location filter (title={{runId}} isolates test data)', [
    q('/api/v1/restaurants?title={{runId}}&' + C + '&radiusMiles=0.01', 'Tiny radius at the centre', expectStatus(200, 'Only Delta sits exactly at the centre', [titlesOf, 'pm.expect(titles).to.have.lengthOf(1);', hasTitle('Delta')])),
    q('/api/v1/restaurants?title={{runId}}&' + C + '&radiusMiles=1', 'Radius 1 mile', expectStatus(200, 'Alpha and Delta are within 1 mile', [titlesOf, 'pm.expect(titles).to.have.lengthOf(2);', hasTitle('Alpha'), hasTitle('Delta'), lacksTitle('Beta')])),
    q('/api/v1/restaurants?title={{runId}}&' + C + '&radiusMiles=5', 'Radius 5 miles', expectStatus(200, 'Berlin restaurants within 5 miles, not Hamburg or Paris', [titlesOf, 'pm.expect(titles).to.have.lengthOf(3);', hasTitle('Alpha'), hasTitle('Beta'), hasTitle('Delta'), lacksTitle('Gamma'), lacksTitle('Epsilon')])),
    q('/api/v1/restaurants?title={{runId}}&' + C + '&radiusMiles=300', 'Radius 300 miles', expectStatus(200, 'Hamburg (~158 mi) is in, Paris (~545 mi) is out', [titlesOf, 'pm.expect(titles).to.have.lengthOf(4);', hasTitle('Gamma'), lacksTitle('Epsilon')])),
    q('/api/v1/restaurants?title={{runId}}&' + C + '&radiusMiles=1000', 'Maximum radius 1000 miles', expectStatus(200, 'Everything is within 1000 miles', ['pm.expect(pm.response.json().totalElements).to.eql(5);'])),
    q('/api/v1/restaurants?title={{runId}}&latitude=53.5511&longitude=9.9937&radiusMiles=5', 'Centred on Hamburg', expectStatus(200, 'Only Gamma near Hamburg', [titlesOf, 'pm.expect(titles).to.have.lengthOf(1);', hasTitle('Gamma')])),
    q('/api/v1/restaurants?title=Bistro%20{{runId}}&' + C + '&radiusMiles=5', 'Title and radius combined', expectStatus(200, 'Both filters apply together', [titlesOf, 'pm.expect(titles).to.have.lengthOf(1);', hasTitle('Alpha')])),
    q('/api/v1/restaurants?title=Gamma%20Harbor&' + C + '&radiusMiles=5', 'Title matches but is out of radius', expectStatus(200, 'Out-of-radius match is excluded', [...listShape, 'pm.expect(b.content).to.have.lengthOf(0);'])),
    q('/api/v1/restaurants?title={{runId}}&' + C + '&radiusMiles=300&size=2', 'Pagination inside radius search', expectStatus(200, 'Radius results paginate', [...listShape, 'pm.expect(b.content).to.have.lengthOf(2);', 'pm.expect(b.totalElements).to.eql(4);', 'pm.expect(b.totalPages).to.eql(2);'])),
    bad('/api/v1/restaurants?latitude=52.52', 'Only latitude'),
    bad('/api/v1/restaurants?' + C, 'Coordinates without radius'),
    bad('/api/v1/restaurants?radiusMiles=5', 'Radius without coordinates'),
    bad('/api/v1/restaurants?latitude=52.52&radiusMiles=5', 'Latitude and radius without longitude'),
    bad('/api/v1/restaurants?' + C + '&radiusMiles=0', 'Radius of 0'),
    bad('/api/v1/restaurants?' + C + '&radiusMiles=-3', 'Negative radius'),
    bad('/api/v1/restaurants?' + C + '&radiusMiles=1000.5', 'Radius above 1000'),
    bad('/api/v1/restaurants?latitude=91&longitude=13.405&radiusMiles=5', 'Latitude above 90'),
    bad('/api/v1/restaurants?latitude=-91&longitude=13.405&radiusMiles=5', 'Latitude below -90'),
    bad('/api/v1/restaurants?latitude=52.52&longitude=181&radiusMiles=5', 'Longitude above 180'),
    bad('/api/v1/restaurants?latitude=52.52&longitude=-181&radiusMiles=5', 'Longitude below -180'),
    req('Non-numeric latitude', { url: '/api/v1/restaurants?latitude=abc&longitude=13.4&radiusMiles=5', tests: expectStatus(400, 'latitude=abc returns 400') }),
    req('NaN radius', { url: '/api/v1/restaurants?' + C + '&radiusMiles=NaN', tests: expectStatus(400, 'radiusMiles=NaN returns 400') })
  ]),
  folder('Single restaurant', [
    req('Get restaurant by id', { url: '/api/v1/restaurants/{{restaurantAlphaId}}', tests: expectStatus(200, 'Returns Alpha with every documented field', [
      ...restaurantShape, "pm.expect(r.id).to.eql(pm.environment.get('restaurantAlphaId'));", "pm.expect(r.title).to.include('Alpha Bistro');"]) }),
    req('Unknown restaurant id', { url: '/api/v1/restaurants/' + NIL_UUID, tests: expectProblem(404, 'Unknown id returns 404', ["pm.expect(pm.response.json().detail).to.eql('Restaurant was not found.');"]) }),
    req('Malformed restaurant id', { url: '/api/v1/restaurants/not-a-uuid', tests: expectStatus(400, 'Malformed id returns 400') })
  ])
]);

// ---------------------------------------------------------------- 06 reviews
const createReview = (name, who, body, tests, extraPre) => req(name, { method: 'POST', url: '/api/v1/reviews', auth: who, body, tests, pre: extraPre });
const reviewShape = (who, rating) => [
  'var r = pm.response.json();',
  'pm.expect(r.id).to.match(' + UUID_RE + ');',
  "pm.expect(r.reviewerId).to.eql(pm.environment.get('" + who + "Id'));",
  'pm.expect(r.rating).to.eql(' + rating + ');',
  "pm.expect(r).to.have.property('reviewText');",
  'pm.expect(new Date(r.createdAt).getTime()).to.be.within(Date.now() - 600000, Date.now() + 600000);'
];
const badReview = (name, body) => createReview(name, 'reviewerToken', body, expectProblem(400, name + ' returns 400'));

const f06 = folder('06 - Reviews', [
  folder('Create', [
    createReview('Reviewer creates a 5-star review for Alpha', 'reviewerToken', rv(), expectStatus(201, 'Review created', [
      ...reviewShape('reviewer', 5),
      "pm.expect(r.restaurantId).to.eql(pm.environment.get('restaurantAlphaId'));",
      "pm.expect(r.reviewText).to.eql('Great food and friendly staff.');",
      "pm.environment.set('reviewId', r.id);"
    ])),
    createReview('Second reviewer creates a 2-star review for Alpha', 'reviewer2Token', rv({ reviewText: 'Service was slow.', rating: 2 }),
      expectStatus(201, 'Second review created', [...reviewShape('reviewer2', 2)])),
    createReview('Review text at the 5000 char limit (Beta)', 'reviewerToken', rv({ restaurantId: '{{restaurantBetaId}}', reviewText: 'x'.repeat(5000), rating: 4 }),
      expectStatus(201, '5000-character review accepted', ['pm.expect(pm.response.json().reviewText).to.have.lengthOf(5000);'])),
    createReview('Review text is trimmed (Gamma)', 'reviewerToken', rv({ restaurantId: '{{restaurantGammaId}}', reviewText: '   padded text   ', rating: 3 }),
      expectStatus(201, 'Whitespace around text is trimmed', ["pm.expect(pm.response.json().reviewText).to.eql('padded text');"])),
    createReview('Rating boundary: 1 star (Delta)', 'reviewerToken', rv({ restaurantId: '{{restaurantDeltaId}}', rating: 1 }),
      expectStatus(201, 'Rating 1 accepted', ['pm.expect(pm.response.json().rating).to.eql(1);']))
  ]),
  folder('Create: validation and authorization', [
    createReview('Duplicate review for the same restaurant', 'reviewerToken', rv({ reviewText: 'Trying again' }),
      expectProblem(409, 'Second review by the same reviewer returns 409', ["pm.expect(pm.response.json().detail).to.include('only one review')"])),
    badReview('Rating 0', rv({ restaurantId: '{{restaurantEpsilonId}}', rating: 0 })),
    badReview('Rating 6', rv({ restaurantId: '{{restaurantEpsilonId}}', rating: 6 })),
    badReview('Negative rating', rv({ restaurantId: '{{restaurantEpsilonId}}', rating: -1 })),
    badReview('Missing rating', rv({ restaurantId: '{{restaurantEpsilonId}}', rating: undefined })),
    createReview('Non-numeric rating', 'reviewerToken', rv({ restaurantId: '{{restaurantEpsilonId}}', rating: 'five' }), expectStatus(400, 'Rating "five" returns 400')),
    badReview('Missing review text', rv({ restaurantId: '{{restaurantEpsilonId}}', reviewText: undefined })),
    badReview('Blank review text', rv({ restaurantId: '{{restaurantEpsilonId}}', reviewText: '    ' })),
    badReview('Review text over 5000 chars', rv({ restaurantId: '{{restaurantEpsilonId}}', reviewText: 'x'.repeat(5001) })),
    badReview('Missing restaurantId', rv({ restaurantId: undefined })),
    createReview('Malformed restaurantId', 'reviewerToken', rv({ restaurantId: 'abc' }), expectStatus(400, 'Malformed restaurantId returns 400')),
    createReview('Unknown restaurant', 'reviewerToken', rv({ restaurantId: NIL_UUID }), expectProblem(404, 'Unknown restaurant returns 404')),
    createReview('Malformed JSON', 'reviewerToken', '{ "rating": ', expectStatus(400, 'Malformed JSON returns 400')),
    createReview('Owner cannot review', 'ownerToken', rv({ restaurantId: '{{restaurantEpsilonId}}' }), expectStatus(403, 'Owner gets 403')),
    req('Anonymous cannot review', { method: 'POST', url: '/api/v1/reviews', body: rv({ restaurantId: '{{restaurantEpsilonId}}' }), tests: expectStatus(401, 'Anonymous gets 401') })
  ]),
  folder('List', [
    q('/api/v1/reviews?restaurantId={{restaurantAlphaId}}', 'Filter by restaurant', expectStatus(200, 'Alpha has exactly its 2 reviews, newest first', [
      ...listShape,
      'pm.expect(b.totalElements).to.eql(2);',
      "b.content.forEach(function (r) { pm.expect(r.restaurantId).to.eql(pm.environment.get('restaurantAlphaId')); });",
      "pm.expect(b.content[0].reviewerId, 'newest first').to.eql(pm.environment.get('reviewer2Id'));",
      "pm.expect(b.content[0]).to.include.keys(['id', 'restaurantId', 'reviewerId', 'reviewText', 'rating', 'createdAt']);"
    ])),
    q('/api/v1/reviews?restaurantId={{restaurantAlphaId}}&size=1&page=1', 'Pagination within a restaurant', expectStatus(200, 'Page 1 of size 1 is the older review', [
      ...listShape, 'pm.expect(b.content).to.have.lengthOf(1);', 'pm.expect(b.totalPages).to.eql(2);', 'pm.expect(b.last).to.be.true;',
      "pm.expect(b.content[0].id).to.eql(pm.environment.get('reviewId'));"
    ])),
    q('/api/v1/reviews?restaurantId={{restaurantEpsilonId}}', 'Restaurant without reviews', expectStatus(200, 'Empty page', [...listShape, 'pm.expect(b.totalElements).to.eql(0);'])),
    q('/api/v1/reviews?restaurantId=' + NIL_UUID, 'Unknown restaurant filter', expectStatus(200, 'Unknown restaurant yields an empty page', [...listShape, 'pm.expect(b.content).to.have.lengthOf(0);'])),
    q('/api/v1/reviews', 'No filter', expectStatus(200, 'All reviews, default paging', [...listShape, 'pm.expect(b.page).to.eql(0);', 'pm.expect(b.size).to.eql(20);', 'pm.expect(b.totalElements).to.be.at.least(5);'])),
    bad('/api/v1/reviews?restaurantId=abc', 'Malformed restaurantId filter'),
    bad('/api/v1/reviews?size=101', 'Review size above 100'),
    bad('/api/v1/reviews?size=0', 'Review size of 0'),
    bad('/api/v1/reviews?page=-1', 'Review negative page')
  ]),
  folder('Average rating on restaurants', [
    q('/api/v1/restaurants/{{restaurantAlphaId}}', 'Alpha average = (5+2)/2', expectStatus(200, 'Average 3.5 over 2 reviews', ['var r = pm.response.json();', 'pm.expect(r.averageRating).to.be.closeTo(3.5, 0.01);', 'pm.expect(r.reviewCount).to.eql(2);'])),
    q('/api/v1/restaurants/{{restaurantBetaId}}', 'Beta has one 4-star review', expectStatus(200, 'Average 4 over 1 review', ['var r = pm.response.json();', 'pm.expect(r.averageRating).to.be.closeTo(4, 0.01);', 'pm.expect(r.reviewCount).to.eql(1);'])),
    q('/api/v1/restaurants/{{restaurantEpsilonId}}', 'Epsilon is unrated', expectStatus(200, 'null average and 0 reviews', ['var r = pm.response.json();', 'pm.expect(r.averageRating).to.eql(null);', 'pm.expect(r.reviewCount).to.eql(0);'])),
    q('/api/v1/restaurants?title=Alpha%20Bistro%20{{runId}}', 'Listing shows the average', expectStatus(200, 'List item carries averageRating and reviewCount', ['var r = pm.response.json().content[0];', 'pm.expect(r.averageRating).to.be.closeTo(3.5, 0.01);', 'pm.expect(r.reviewCount).to.eql(2);']))
  ])
]);

// ---------------------------------------------------------------- 07 recently viewed
const view = (name, who, id, code, tests) => req(name, { method: 'POST', url: '/api/v1/restaurants/' + id + '/views', auth: who, tests: tests || expectStatus(code, name + ' returns ' + code, code === 204 ? ["pm.expect(pm.response.text()).to.eql('');"] : []) });
const recentShape = [
  'var list = pm.response.json();',
  'pm.expect(list).to.be.an("array");',
  "var titles = list.map(function (v) { return v.restaurant.title; });"
];
const limitSetupPre = [
  ...TRACK,
  "pm.environment.set('limitSetupError', '');",
  "var base = pm.environment.get('baseUrl');",
  "var runId = pm.environment.get('runId');",
  'function send(o) { return new Promise(function (res, rej) { pm.sendRequest(o, function (e, r) { e ? rej(e) : res(r); }); }); }',
  'function post(p, tok, body) {',
  "    var o = { url: base + p, method: 'POST', header: { Authorization: 'Bearer ' + tok } };",
  "    if (body) { o.header['Content-Type'] = 'application/json'; o.body = { mode: 'raw', raw: JSON.stringify(body) }; }",
  '    return send(o);',
  '}',
  '(async function () {',
  '    try {',
  '        for (var i = 1; i <= 12; i++) {',
  "            var n = (i < 10 ? '0' : '') + i;",
  "            var c = await post('/api/v1/restaurants', pm.environment.get('ownerToken'), { title: 'Limit ' + n + ' ' + runId, previewImageUrl: 'https://example.com/l.jpg', description: 'limit test', latitude: 10, longitude: 10 });",
  "            if (c.code !== 201) { throw new Error('create ' + n + ' -> ' + c.code); }",
  '            var id = c.json().id;',
  "            track(id, 'owner');",
  "            var v = await post('/api/v1/restaurants/' + id + '/views', pm.environment.get('reviewer2Token'));",
  "            if (v.code !== 204) { throw new Error('view ' + n + ' -> ' + v.code); }",
  '        }',
  '    } catch (e) {',
  "        pm.environment.set('limitSetupError', String(e));",
  '    }',
  '})();'
];

const f07 = folder('07 - Recently viewed (reviewer only)', [
  req('New reviewer starts with an empty list', { url: '/api/v1/me/recently-viewed', auth: 'reviewerToken', tests: expectStatus(200, 'Empty array', ['pm.expect(pm.response.json()).to.eql([]);']) }),
  view('Record view: Alpha', 'reviewerToken', '{{restaurantAlphaId}}', 204),
  view('Record view: Beta', 'reviewerToken', '{{restaurantBetaId}}', 204),
  view('Record view: Gamma', 'reviewerToken', '{{restaurantGammaId}}', 204),
  view('Record view: Alpha again', 'reviewerToken', '{{restaurantAlphaId}}', 204),
  req('List shows most recent first without duplicates', { url: '/api/v1/me/recently-viewed', auth: 'reviewerToken', tests: expectStatus(200, 'Alpha, Gamma, Beta in that order', [
    ...recentShape,
    'pm.expect(list).to.have.lengthOf(3);',
    "pm.expect(titles[0]).to.include('Alpha');",
    "pm.expect(titles[1]).to.include('Gamma');",
    "pm.expect(titles[2]).to.include('Beta');",
    "pm.expect(list[0]).to.have.property('viewedAt');",
    "pm.expect(list[0].restaurant).to.include.keys(['id', 'title', 'previewImageUrl', 'latitude', 'longitude', 'description', 'averageRating', 'reviewCount']);",
    "pm.expect(list[0].restaurant.averageRating).to.be.closeTo(3.5, 0.01);"
  ]) }),
  view('Unknown restaurant', 'reviewerToken', NIL_UUID, 404, expectProblem(404, 'Unknown restaurant returns 404')),
  view('Malformed restaurant id', 'reviewerToken', 'not-a-uuid', 400, expectStatus(400, 'Malformed id returns 400')),
  req('Anonymous cannot list', { url: '/api/v1/me/recently-viewed', tests: expectStatus(401, 'Anonymous gets 401') }),
  req('Owner cannot list', { url: '/api/v1/me/recently-viewed', auth: 'ownerToken', tests: expectStatus(403, 'Owner gets 403') }),
  req('Lists are per user', { url: '/api/v1/me/recently-viewed', auth: 'reviewer2Token', tests: expectStatus(200, 'Second reviewer sees nothing yet', ['pm.expect(pm.response.json()).to.eql([]);']) }),
  req('Ten-item limit: view 12 restaurants, list returns 10', {
    url: '/api/v1/me/recently-viewed', auth: 'reviewer2Token', pre: limitSetupPre,
    tests: [
      ...test('Setup created and viewed 12 restaurants', ["pm.expect(pm.environment.get('limitSetupError')).to.eql('');"]),
      ...expectStatus(200, 'Only the 10 most recent are returned', [
        ...recentShape,
        'pm.expect(list).to.have.lengthOf(10);',
        "pm.expect(titles[0]).to.include('Limit 12');",
        "pm.expect(titles[9]).to.include('Limit 03');",
        "pm.expect(titles.join('|')).to.not.include('Limit 01');",
        "pm.expect(titles.join('|')).to.not.include('Limit 02');"
      ])
    ]
  }),
  view('Record view: Alpha as second reviewer', 'reviewer2Token', '{{restaurantAlphaId}}', 204),
  req('Newest view pushes out the oldest', { url: '/api/v1/me/recently-viewed', auth: 'reviewer2Token', tests: expectStatus(200, 'Alpha first, still 10 items, Limit 03 dropped', [
    ...recentShape,
    'pm.expect(list).to.have.lengthOf(10);',
    "pm.expect(titles[0]).to.include('Alpha');",
    "pm.expect(titles.join('|')).to.not.include('Limit 03');"
  ]) })
]);

// ---------------------------------------------------------------- 08 owner management
const badCreate = (name, body, tests) => req(name, { method: 'POST', url: '/api/v1/restaurants', auth: 'ownerToken', body, tests: tests || expectProblem(400, name + ' returns 400') });
const f08 = folder('08 - Owner restaurant management', [
  folder('Create: validation', [
    badCreate('Missing title', rb({ title: undefined })),
    badCreate('Blank title', rb({ title: '   ' })),
    badCreate('Title over 200 chars', rb({ title: 'T'.repeat(201) })),
    badCreate('Missing preview image', rb({ previewImageUrl: undefined })),
    badCreate('Missing description', rb({ description: undefined })),
    badCreate('Description over 10000 chars', rb({ description: 'd'.repeat(10001) })),
    badCreate('Address over 500 chars', rb({ latitude: undefined, longitude: undefined, address: 'a'.repeat(501) })),
    badCreate('No coordinates and no address', rb({ latitude: undefined, longitude: undefined }), expectProblem(400, 'Location is required', ["pm.expect(pm.response.json().detail).to.include('Coordinates or an address')"])),
    badCreate('Latitude without longitude', rb({ longitude: undefined }), expectProblem(400, 'Half a coordinate is rejected', ["pm.expect(pm.response.json().detail).to.include('together')"])),
    badCreate('Latitude out of range', rb({ latitude: 90.5 })),
    badCreate('Longitude out of range', rb({ longitude: -180.5 })),
    badCreate('Coordinates and address together', rb({ address: 'Alexanderplatz, Berlin, Germany' }), expectProblem(400, 'Ambiguous location is rejected', ["pm.expect(pm.response.json().detail).to.include('not both')"])),
    badCreate('Non-numeric latitude', rb({ latitude: 'north' }), expectStatus(400, 'Non-numeric latitude returns 400')),
    badCreate('Malformed JSON', '{ "title": ', expectStatus(400, 'Malformed JSON returns 400')),
    badCreate('Empty object', '{}')
  ]),
  folder('Create: boundaries', [
    req('Title of exactly 200 chars with extreme coordinates', {
      method: 'POST', url: '/api/v1/restaurants', auth: 'ownerToken',
      body: rb({ title: 'T'.repeat(200), latitude: 90, longitude: -180 }),
      tests: [...TRACK, ...expectStatus(201, 'Boundary values accepted', ['var r = pm.response.json();', 'pm.expect(r.title).to.have.lengthOf(200);', 'pm.expect(r.latitude).to.eql(90);', 'pm.expect(r.longitude).to.eql(-180);', "track(r.id, 'owner');"])]
    }),
    req('Fields are trimmed', {
      method: 'POST', url: '/api/v1/restaurants', auth: 'ownerToken',
      body: rb({ title: '   Padded {{runId}}   ', description: '  padded description  ', previewImageUrl: '  https://example.com/p.jpg  ' }),
      tests: [...TRACK, ...expectStatus(201, 'Title, description and image URL are trimmed', ['var r = pm.response.json();', "pm.expect(r.title).to.eql('Padded ' + pm.environment.get('runId'));", "pm.expect(r.description).to.eql('padded description');", "pm.expect(r.previewImageUrl).to.eql('https://example.com/p.jpg');", "track(r.id, 'owner');"])]
    }),
    req('Blank address with coordinates is ignored', {
      method: 'POST', url: '/api/v1/restaurants', auth: 'ownerToken',
      body: rb({ title: 'Blank address {{runId}}', address: '   ' }),
      tests: [...TRACK, ...expectStatus(201, 'Coordinates are used when the address is blank', ['var r = pm.response.json();', 'pm.expect(r.latitude).to.eql(52.52);', "track(r.id, 'owner');"])]
    })
  ]),
  folder('Update and delete lifecycle', [
    req('Create a temp restaurant', {
      method: 'POST', url: '/api/v1/restaurants', auth: 'ownerToken', body: rb({ title: 'Lifecycle {{runId}}' }),
      tests: [...TRACK, ...expectStatus(201, 'Temp restaurant created', ["pm.environment.set('tempId', pm.response.json().id);", "pm.environment.set('tempCreatedAt', pm.response.json().createdAt);", "track(pm.response.json().id, 'owner');"])]
    }),
    req('Reviewer records a view of the temp restaurant', { method: 'POST', url: '/api/v1/restaurants/{{tempId}}/views', auth: 'reviewerToken', tests: expectStatus(204, 'View recorded') }),
    req('Owner updates own restaurant', {
      method: 'PUT', url: '/api/v1/restaurants/{{tempId}}', auth: 'ownerToken',
      body: rb({ title: 'Lifecycle updated {{runId}}', description: 'Updated description', previewImageUrl: 'https://example.com/new.jpg', latitude: 53.5511, longitude: 9.9937 }),
      tests: expectStatus(200, 'Update is applied', [
        'var r = pm.response.json();',
        "pm.expect(r.id).to.eql(pm.environment.get('tempId'));",
        "pm.expect(r.title).to.eql('Lifecycle updated ' + pm.environment.get('runId'));",
        "pm.expect(r.description).to.eql('Updated description');",
        'pm.expect(r.latitude).to.eql(53.5511);',
        'pm.expect(r.longitude).to.eql(9.9937);',
        "pm.expect(new Date(r.createdAt).getTime()).to.eql(new Date(pm.environment.get('tempCreatedAt')).getTime());",
        'pm.expect(new Date(r.updatedAt).getTime()).to.be.at.least(new Date(r.createdAt).getTime());'
      ])
    }),
    q('/api/v1/restaurants/{{tempId}}', 'Update is persisted', expectStatus(200, 'GET reflects the update', ["pm.expect(pm.response.json().title).to.include('Lifecycle updated');"])),
    req('Update with invalid body', { method: 'PUT', url: '/api/v1/restaurants/{{tempId}}', auth: 'ownerToken', body: rb({ title: '' }), tests: expectProblem(400, 'Invalid update returns 400') }),
    req('Update with coordinates and address', { method: 'PUT', url: '/api/v1/restaurants/{{tempId}}', auth: 'ownerToken', body: rb({ address: 'Berlin' }), tests: expectProblem(400, 'Ambiguous update returns 400') }),
    req('Update unknown restaurant', { method: 'PUT', url: '/api/v1/restaurants/' + NIL_UUID, auth: 'ownerToken', body: rb(), tests: expectProblem(404, 'Unknown id returns 404') }),
    req('Update with malformed id', { method: 'PUT', url: '/api/v1/restaurants/abc', auth: 'ownerToken', body: rb(), tests: expectStatus(400, 'Malformed id returns 400') }),
    req('Another owner cannot update', { method: 'PUT', url: '/api/v1/restaurants/{{tempId}}', auth: 'owner2Token', body: rb({ title: 'Hijacked {{runId}}' }), tests: expectProblem(404, 'Foreign restaurant is hidden (404)') }),
    req('Another owner cannot delete', { method: 'DELETE', url: '/api/v1/restaurants/{{tempId}}', auth: 'owner2Token', tests: expectProblem(404, 'Foreign restaurant is hidden (404)') }),
    q('/api/v1/restaurants/{{tempId}}', 'Restaurant untouched by the other owner', expectStatus(200, 'Title is still the owner\'s', ["pm.expect(pm.response.json().title).to.not.include('Hijacked');"])),
    req('Owner deletes own restaurant', { method: 'DELETE', url: '/api/v1/restaurants/{{tempId}}', auth: 'ownerToken', tests: expectStatus(204, 'Delete returns 204', ["pm.expect(pm.response.text()).to.eql('');"]) }),
    q('/api/v1/restaurants/{{tempId}}', 'Deleted restaurant is gone', expectProblem(404, 'GET returns 404')),
    req('Delete the same restaurant twice', { method: 'DELETE', url: '/api/v1/restaurants/{{tempId}}', auth: 'ownerToken', tests: expectProblem(404, 'Second delete returns 404') }),
    req('Deleted restaurant disappears from recently viewed', { url: '/api/v1/me/recently-viewed', auth: 'reviewerToken', tests: expectStatus(200, 'Temp restaurant no longer listed', [
      "var ids = pm.response.json().map(function (v) { return v.restaurant.id; });",
      "pm.expect(ids).to.not.include(pm.environment.get('tempId'));"
    ]) }),
    req('Delete with malformed id', { method: 'DELETE', url: '/api/v1/restaurants/abc', auth: 'ownerToken', tests: expectStatus(400, 'Malformed id returns 400') })
  ]),
  folder('Cascade: deleting a restaurant with reviews', [
    req('Create restaurant to review', {
      method: 'POST', url: '/api/v1/restaurants', auth: 'ownerToken', body: rb({ title: 'Cascade {{runId}}' }),
      tests: expectStatus(201, 'Created', ["pm.environment.set('cascadeId', pm.response.json().id);"])
    }),
    createReview('Review the cascade restaurant', 'reviewerToken', rv({ restaurantId: '{{cascadeId}}' }), expectStatus(201, 'Review created')),
    req('Delete restaurant that has reviews', { method: 'DELETE', url: '/api/v1/restaurants/{{cascadeId}}', auth: 'ownerToken', tests: expectStatus(204, 'Delete succeeds (no 500 from FK)') }),
    q('/api/v1/reviews?restaurantId={{cascadeId}}', 'Reviews were removed with the restaurant', expectStatus(200, 'No reviews left', ['pm.expect(pm.response.json().totalElements).to.eql(0);']))
  ])
]);

// ---------------------------------------------------------------- 09 geocoding
const skip502 = (inner) => [
  'if (pm.response.code === 502) {',
  "    pm.test.skip('Geocoder unreachable (502): needs internet from the API container');",
  '} else {',
  ...inner.map((l) => '    ' + l),
  '}'
];
const near = (lat, lon) => [
  'var r = pm.response.json();',
  'pm.expect(r.latitude).to.be.closeTo(' + lat + ', 0.05);',
  'pm.expect(r.longitude).to.be.closeTo(' + lon + ', 0.05);'
];
const f09 = folder('09 - Address geocoding (needs internet)', [
  req('Create from address only', {
    method: 'POST', url: '/api/v1/restaurants', auth: 'ownerToken',
    body: rb({ title: 'Geo Alexanderplatz {{runId}}', latitude: undefined, longitude: undefined, address: 'Alexanderplatz, Berlin, Germany' }),
    tests: [...TRACK, ...skip502([
      ...expectStatus(201, 'Coordinates are resolved from the address', [...near(52.52, 13.41), "pm.expect(r.address).to.include('Alexanderplatz');", "pm.environment.set('geoId', r.id);", "track(r.id, 'owner');"])
    ])]
  }),
  req('Geocoded restaurant is found by radius search', {
    url: '/api/v1/restaurants?title=Geo%20Alexanderplatz%20{{runId}}&latitude=52.5219&longitude=13.4132&radiusMiles=2',
    tests: expectStatus(200, 'Resolved coordinates place it near Alexanderplatz', [
      "if (pm.environment.get('geoId')) { pm.expect(pm.response.json().totalElements).to.eql(1); } else { pm.test.skip('Geocoder was unavailable'); }"
    ])
  }),
  req('Update using an address', {
    method: 'PUT', url: '/api/v1/restaurants/{{geoId}}', auth: 'ownerToken',
    body: rb({ title: 'Geo Brandenburg {{runId}}', latitude: undefined, longitude: undefined, address: 'Brandenburger Tor, Berlin, Germany' }),
    tests: skip502([
      "if (!pm.environment.get('geoId')) { pm.test.skip('Create step was skipped'); } else {",
      ...expectStatus(200, 'Update re-resolves coordinates', [...near(52.516, 13.378), "pm.expect(r.address).to.include('Brandenburger')"]).map((l) => '    ' + l),
      '}'
    ])
  }),
  req('Unresolvable address returns 422', {
    method: 'POST', url: '/api/v1/restaurants', auth: 'ownerToken',
    body: rb({ title: 'Nowhere {{runId}}', latitude: undefined, longitude: undefined, address: 'zzzqqq nonexistent street 99999xyz, Nowhereland' }),
    tests: skip502(expectProblem(422, 'Unknown address is a client error (422), not a server error'))
  }),
  req('Address-only create still requires other fields', {
    method: 'POST', url: '/api/v1/restaurants', auth: 'ownerToken',
    body: rb({ title: undefined, latitude: undefined, longitude: undefined, address: 'Alexanderplatz, Berlin, Germany' }),
    tests: expectProblem(400, 'Validation runs before geocoding')
  })
]);

// ---------------------------------------------------------------- 10 cleanup
const f10 = folder('10 - Cleanup', [
  req('Delete every restaurant created by this run', {
    url: '/api/v1/restaurants?title={{runId}}',
    pre: [
      "pm.environment.set('cleanupError', '');",
      "var base = pm.environment.get('baseUrl');",
      "var items = JSON.parse(pm.environment.get('cleanupIds') || '[]');",
      'function del(id, tok) { return new Promise(function (res, rej) { pm.sendRequest({ url: base + "/api/v1/restaurants/" + id, method: "DELETE", header: { Authorization: "Bearer " + tok } }, function (e, r) { e ? rej(e) : res(r); }); }); }',
      '(async function () {',
      '    try {',
      '        for (var i = 0; i < items.length; i++) {',
      "            var tok = pm.environment.get(items[i].who + 'Token');",
      '            var r = await del(items[i].id, tok);',
      "            if (r.code !== 204 && r.code !== 404) { throw new Error(items[i].id + ' -> ' + r.code); }",
      '        }',
      '    } catch (e) {',
      "        pm.environment.set('cleanupError', String(e));",
      '    }',
      '})();'
    ],
    tests: [
      ...test('All deletes succeeded', ["pm.expect(pm.environment.get('cleanupError')).to.eql('');"]),
      ...expectStatus(200, 'No restaurants from this run remain', ['pm.expect(pm.response.json().totalElements).to.eql(0);'])
    ]
  })
]);

// ---------------------------------------------------------------- assemble
const collection = {
  info: {
    _postman_id: 'cda99cf1-9300-4b13-95db-565f2de44951',
    name: 'Restaurant Review API',
    description: [
      'End-to-end test suite for the Restaurant Review API. Generated by postman/scripts/generate-collection.js.',
      '',
      'Run the folders in order (00 to 10) with the "Restaurant Review API - Local" environment. Each run creates uniquely named data ({{runId}}) and removes its restaurants in folder 10.',
      '',
      'Optional: set jwtSecretBase64 in the environment to the same value as JWT_SECRET_BASE64 of the running API to enable the forged/expired-token tests. Folder 09 needs the API container to reach the internet (Nominatim).'
    ].join('\n'),
    schema: 'https://schema.getpostman.com/json/collection/v2.1.0/collection.json'
  },
  event: [{
    listen: 'test',
    script: { type: 'text/javascript', exec: test('Response time is under 15 seconds', ['pm.expect(pm.response.responseTime).to.be.below(15000);']) }
  }],
  item: [f00, f01, f02, f03, f04, f05, f06, f07, f08, f09, f10]
};

const envVars = [
  ['baseUrl', 'http://localhost:8080', 'default'],
  ['jwtIssuer', 'restaurant-review-api', 'default'],
  ['jwtSecretBase64', '', 'secret'],
  ['testPassword', 'Password123!', 'secret'],
  ['runId', '', 'default'],
  ['cleanupIds', '[]', 'default'],
  ['limitSetupError', '', 'default'],
  ['cleanupError', '', 'default'],
  ['ownerEmail', '', 'default'], ['ownerId', '', 'default'], ['ownerToken', '', 'secret'],
  ['owner2Email', '', 'default'], ['owner2Id', '', 'default'], ['owner2Token', '', 'secret'],
  ['reviewerEmail', '', 'default'], ['reviewerId', '', 'default'], ['reviewerToken', '', 'secret'],
  ['reviewer2Email', '', 'default'], ['reviewer2Id', '', 'default'], ['reviewer2Token', '', 'secret'],
  ['minPwdEmail', '', 'default'], ['maxPwdEmail', '', 'default'],
  ['restaurantAlphaId', '', 'default'], ['restaurantBetaId', '', 'default'], ['restaurantGammaId', '', 'default'],
  ['restaurantDeltaId', '', 'default'], ['restaurantEpsilonId', '', 'default'],
  ['reviewId', '', 'default'], ['page0Ids', '', 'default'],
  ['tempId', '', 'default'], ['tempCreatedAt', '', 'default'], ['cascadeId', '', 'default'], ['geoId', '', 'default']
];
const environment = {
  id: '5314474f-c261-41af-9722-f0ef2dc31a96',
  name: 'Restaurant Review API - Local',
  values: envVars.map(([key, value, type]) => ({ key, value, type, enabled: true })),
  _postman_variable_scope: 'environment'
};

fs.writeFileSync(COLLECTION_FILE, J(collection));
fs.writeFileSync(ENV_FILE, J(environment));
let count = 0;
(function walk(items) { items.forEach((i) => (i.item ? walk(i.item) : count++)); })(collection.item);
console.log('Wrote ' + count + ' requests in ' + collection.item.length + ' folders.');
