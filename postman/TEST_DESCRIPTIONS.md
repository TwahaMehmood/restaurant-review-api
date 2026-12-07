# Restaurant Review API - Test Descriptions

Each section matches a top-level folder in the Postman collection, and each sub-heading matches a sub-folder. Tests are listed by request name.

Roles: **Owner** = manages restaurants. **Reviewer** = writes reviews and has a recently-viewed list. Shared state (`runId`, user ids, tokens, restaurant ids) is passed between requests through environment variables, so run the folders in order.

---

## 00 - Health and docs
| Request | What it checks |
|---|---|
| Health check | Service reports UP, and every response carries a correlation ID. |
| OpenAPI document is public | The OpenAPI doc is served without auth and lists the main paths. |
| Unknown route is denied | A path that isn't mapped is never served (401/403). |
| Unsupported HTTP method returns 405 | A POST to the GET-only OpenAPI endpoint returns 405. |

## 01 - Auth: sign up
### Happy path
| Request | What it checks |
|---|---|
| Sign up owner / second owner | Owner accounts are created (201). |
| Sign up reviewer / second reviewer | Reviewer accounts are created (201). |
| Email is stored lower-cased | The returned email is normalized to lower case. |
| Padded email is trimmed and lowercased | Registration accepts surrounding spaces and returns the normalized email. |
| Password at minimum length (4) | A 4-character password is accepted. |
| Password at maximum length (72) | A 72-character password is accepted. |

### Validation and edge cases
| Request | What it checks |
|---|---|
| Duplicate email returns 409 | Registering an existing email is rejected. |
| Duplicate email in different case | Email uniqueness is case-insensitive. |
| Missing / Blank / Malformed email | Each returns 400. |
| Email longer than 254 chars | Over-long email returns 400. |
| Missing password | Returns 400. |
| Password shorter than 4 / longer than 72 chars | Both return 400. |
| Multi-byte password over 72 bytes | 40 chars that take 80 UTF-8 bytes are rejected (BCrypt 72-byte limit). |
| Missing role | Returns 400. |
| Lowercase role | Role values are case-sensitive. |
| Unknown role ADMIN | ADMIN can't be self-assigned. |
| Empty object / Malformed JSON | Both return 400. |
| Explicit JSON nulls | Null email, password and role return 400 without a server error. |
| Mass-assigned fields are ignored | Client-supplied `id` / `passwordHash` are not honored or leaked. |

## 02 - Auth: login
### Happy path
| Request | What it checks |
|---|---|
| Login owner / second owner / reviewer / second reviewer | A token is issued and saved for later folders. |
| Login is case-insensitive on email | An upper-cased email still logs in. |
| Login with minimum-length / 72-character password | Both boundary passwords can log in. |

### Failures and edge cases
| Request | What it checks |
|---|---|
| Empty body / Missing email / Missing password / Malformed email | Each returns 400. |
| Password shorter than 4 chars | Returns 400. |
| GET on login is not allowed | `GET /auth/login` is not served. |
| Wrong password | Returns 401. |
| Unknown email | Returns the same 401 message as a wrong password (no user enumeration). |
| Multi-byte password over 72 bytes | Returns 401. |
| SQL injection attempt | An injection payload never authenticates. |

## 03 - Authorization and tokens
### Anonymous access
| Request | What it checks |
|---|---|
| No token: create restaurant / create review / delete restaurant / update restaurant / recently viewed / record view | Protected endpoints return 401 without a token. |
| Public: restaurant listing / review listing | These listings need no token. |

### Invalid tokens
| Request | What it checks |
|---|---|
| Garbage bearer token | Returns 401. |
| Empty Bearer token | Returns 401. |
| Basic auth instead of Bearer | The Basic scheme returns 401. |
| Token signed with the wrong secret | A forged signature is rejected. |
| Token with alg none | An unsigned token is rejected. |
| Privilege escalation by editing token payload | A reviewer token edited to OWNER is rejected (signature mismatch). |

### Role matrix
| Request | What it checks |
|---|---|
| Owner cannot create a review / read recently viewed / record a view | Owner gets 403. |
| Reviewer cannot create / update / delete a restaurant | Reviewer gets 403. |

### Tokens signed with the real secret
These tests need `jwtSecretBase64` set to the same value as the server's `JWT_SECRET_BASE64`. They are skipped when it is empty.

| Request | What it checks |
|---|---|
| Control: correctly signed token is accepted | A token we sign ourselves is accepted (200). This proves the secret is correct. |
| Expired token | Returns 401. |
| Wrong issuer | A token from another issuer returns 401. |
| Valid token for an account that does not exist | Expects 404 with a problem `detail` and no leaked internals (no stack traces, SQL errors or `passwordHash`). |

## 04 - Restaurant setup (owners)
Creates the fixtures used by later folders. Each request checks that the restaurant is created and saves its id.

| Request | Purpose |
|---|---|
| Alpha Bistro (Berlin), Beta Table (Berlin) | Berlin restaurants, owner 1. |
| Gamma Harbor Grill (Hamburg) | Hamburg restaurant, owner 1. |
| Delta 50%_Deal Café (Berlin centre) | Berlin centre; its title contains `%`, `_`, and accented text for filter tests. |
| Epsilon Cafe (Paris) | Paris restaurant, owner 2. |

## 05 - Restaurant listing (public)
### Pagination
| Request | What it checks |
|---|---|
| Defaults | Defaults are page 0, size 20. |
| First page of 2 / Last page / Page beyond the end | Paging returns the correct slices. An out-of-range page is empty, not an error. |
| Second page does not repeat page 1 | No overlap between pages. |
| Minimum size 1 / Maximum size 100 | Both boundaries are allowed. |
| size 0 / size above 100 / negative size / negative page | Each returns 400. |
| Non-numeric page / size | Each returns 400. |

### Title filter
| Request | What it checks |
|---|---|
| Common run id | All five test restaurants match. |
| Case-insensitive / Upper-case / Partial match in the middle | Matching is case-insensitive substring. |
| Surrounding whitespace is trimmed | A padded query still matches. |
| Blank title is ignored | Behaves like no filter. |
| No match | Returns an empty page. |
| Literal percent sign / underscore | `%` and `_` are literals, not SQL wildcards. |
| Accented partial match | A case-insensitive query matches `Café`. |
| SQL injection in title | The string is treated as a non-matching title. |

### Location filter
| Request | What it checks |
|---|---|
| Radius 1 / 5 / 300 miles, Maximum radius 1000, Centred on Hamburg, Tiny radius at the centre | Distance filtering returns the right restaurants for each radius and centre. |
| Radius search centred at (0,0) | Zero-valued coordinates are accepted and return a page. |
| Pagination inside radius search | Radius results paginate. |
| Title and radius combined / Title matches but is out of radius | Both filters apply together. |
| Coordinates without radius, Radius without coordinates, Only latitude, Latitude without longitude | Incomplete parameter sets return 400. |
| Latitude above 90 / below -90, Longitude above 180 / below -180 | Out-of-range coordinates return 400. |
| Radius of 0 / negative / above 1000 / NaN, Non-numeric latitude | Invalid radius or coordinate values return 400. |

### Single restaurant
| Request | What it checks |
|---|---|
| Get restaurant by id | Returns Alpha with every documented field. |
| Malformed restaurant id | Returns 400. |
| Unknown restaurant id | Returns 404. |

## 06 - Reviews
### Create
| Request | What it checks |
|---|---|
| Reviewer creates a 5-star review for Alpha / Second reviewer creates a 2-star review | Reviews are created. |
| Rating boundary: 1 star (Delta) | Rating 1 is accepted. |
| Review text at the 5000 char limit (Beta) | A 5000-character review is accepted. |
| Review text is trimmed (Gamma) | Surrounding whitespace is trimmed. |

### Create: validation and authorization
| Request | What it checks |
|---|---|
| Anonymous cannot review / Owner cannot review | Anonymous gets 401, owner gets 403. |
| Duplicate review for the same restaurant | The same reviewer gets 409 on a second review. |
| Unknown restaurant | Returns 404. |
| Malformed or missing restaurantId | Returns 400. |
| Missing rating, Rating 0, Rating 6, Negative rating, Non-numeric or fractional rating | Each returns 400. |
| Missing / Blank / Under-10-character review text, Review text over 5000 chars | Each returns 400. |
| Malformed JSON | Returns 400. |

### List
| Request | What it checks |
|---|---|
| No filter | Returns all reviews with default paging. |
| Filter by restaurant | Alpha has exactly its 2 reviews, newest first. |
| Pagination within a restaurant | Page 1 of size 1 is the older review. |
| Restaurant without reviews / Unknown restaurant filter | Both return an empty page. |
| Malformed restaurantId filter, negative page, size 0, size above 100 | Each returns 400. |

### Average rating on restaurants
| Request | What it checks |
|---|---|
| Alpha average | (5+2)/2 = 3.5 over 2 reviews. |
| Beta has one 4-star review | Average 4 over 1 review. |
| Epsilon is unrated | `null` average and 0 reviews. |
| Listing shows the average | List items carry `averageRating` and `reviewCount`. |

## 07 - Recently viewed (reviewer only)
| Request | What it checks |
|---|---|
| Anonymous cannot list / Owner cannot list | 401 for anonymous, 403 for owner. |
| New reviewer starts with an empty list | Returns an empty array. |
| Record view: Alpha / Beta / Gamma / Alpha again | Recording a view returns 204. |
| Consecutive duplicate view of Alpha / Verify list length is 1 | Repeating a view does not add a duplicate. |
| List shows most recent first without duplicates | Order is Alpha, Gamma, Beta. |
| Record view: Alpha as second reviewer / Lists are per user | Each reviewer has their own list. |
| Malformed restaurant id / Unknown restaurant | Return 400 and 404. |
| Ten-item limit: view 12 restaurants | Only the 10 most recent are returned. |
| Newest view pushes out the oldest | The newest view is first, the list stays at 10, and the oldest is dropped. |

## 08 - Owner restaurant management
### Create: validation
| Request | What it checks |
|---|---|
| Blank / Missing title, Title over 200 chars | Each returns 400. |
| Missing description, Description over 10000 chars | Each returns 400. |
| Missing preview image | Returns 400. |
| Non-HTTPS preview image URL | Returns 400. |
| Address over 500 chars | Returns 400. |
| No coordinates and no address | A location is required. |
| Coordinates and address together | The ambiguous location is rejected. |
| Latitude without longitude | Half a coordinate is rejected. |
| Latitude / Longitude out of range, Non-numeric latitude | Each returns 400. |
| Empty object / Malformed JSON | Both return 400. |

### Create: boundaries
| Request | What it checks |
|---|---|
| Title of exactly 200 chars with extreme coordinates | Boundary values are accepted. |
| Fields are trimmed | Title, description and image URL are trimmed. |
| Blank address with coordinates is ignored | Coordinates are used when the address is blank. |

### Update and delete lifecycle
`PUT` replaces the full restaurant; `PATCH` changes only supplied fields. For PATCH,
omitted or null fields remain unchanged, an empty address clears the address, and a
location update requires an address or both coordinates.

| Request | What it checks |
|---|---|
| Create a temp restaurant | A temp restaurant is created. |
| Reviewer records a view of the temp restaurant | The view is recorded. |
| Owner updates own restaurant / Update is persisted | The update is applied and a later GET reflects it. |
| Owner patches only the title | The title changes while omitted fields remain unchanged. |
| Update with invalid body / with coordinates and address / Update with malformed id / Update unknown restaurant | Return 400, 400, 400 and 404. |
| PUT update without description | Returns 400. |
| Another owner cannot update / delete | A foreign restaurant is hidden (404). |
| Restaurant untouched by the other owner | The title is still the original owner's. |
| Owner deletes own restaurant | Returns 204. |
| Deleted restaurant is gone | GET returns 404. |
| Deleted restaurant disappears from recently viewed | The temp restaurant is no longer listed. |
| Delete the same restaurant twice / Delete with malformed id | The second delete returns 404, the malformed id returns 400. |

### Cascade: deleting a restaurant with reviews
| Request | What it checks |
|---|---|
| Create restaurant to review, Review the cascade restaurant | Sets up a restaurant that has a review. |
| Delete restaurant that has reviews | The delete succeeds with no 500 from a foreign key. |
| Reviews were removed with the restaurant | No reviews are left. |

## 09 - Address geocoding (needs internet)
These tests need the API to reach the external geocoder. They skip, or report a note, if it returns 502.

| Request | What it checks |
|---|---|
| Address-only create still requires other fields | Validation runs before geocoding. |
| Create from address only | Coordinates are resolved from the address. |
| Create from padded address | Surrounding whitespace is trimmed before geocoding. |
| Geocoded restaurant is found by radius search | The resolved coordinates place it near Alexanderplatz. |
| Unresolvable address returns 422 | An unknown address is a client error (422), not a server error. |
| Update using an address | Coordinates are re-resolved. |

## 10 - Cleanup
| Request | What it checks |
|---|---|
| Delete every restaurant created by this run | All deletes succeed and no restaurants from this run remain. |
