# BOOK MY CAR — Fifth APK

## Current milestone
- Added a fifth Gradle product flavor: `bookmycar`.
- Independent application ID: `com.example.bookmycar`.
- Separate launcher activity and app label.
- Initial Marathi booking-entry UI scaffold.

## Not yet implemented
- Authentication and owner/driver roles.
- Supabase schema and tested RLS policies.
- Persistent local/offline storage and cloud synchronization.
- Map routing, GPS foreground tracking, owner dashboard and expiring customer tracking links.
- Production privacy/security review and end-to-end tests.

## Security requirements
Never ship a Supabase service-role key in the APK. Use authenticated user sessions and RLS. Customer tracking links must use unguessable, trip-scoped, expiring tokens and must not expose booking/customer details. Track location only during an explicitly started trip with clear driver consent.

## Build
`gradle :app:assembleBookmycarRelease`
