# STARLETTE CRM

Premium, light-theme Android telecalling CRM for Starlette.

## Current starter
- Kotlin + Jetpack Compose
- Light-only visual system: soft lavender canvas, violet gradients, teal and coral status accents
- Admin / Team Lead / Caller preview role switcher
- Dashboard UI starter

## Planned V1 modules
- Role-based authentication and granular permissions
- Projects and project-wise lead assignment
- Personal-SIM call launch with caller-entered outcomes and follow-ups
- Attendance, breaks, targets and performance
- Excel exports for Admin and permitted Team Leads

## Important calling limitation
Personal-SIM call recording and reliable call-duration capture are not guaranteed by Android. The first version must not silently record calls. Centralized call metadata/recordings can be evaluated later with a compliant cloud-telephony integration.

## Build
Open this repository in GitHub Actions or Android Studio and run:
`gradle :app:assembleDebug`
