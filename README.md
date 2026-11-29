<div align="center">

# BlinkStay

**A full-stack hotel and stay booking platform built with Spring Boot and React.**

Guests discover, book and review stays, hosts manage listings and reservations, and admins moderate the platform.

### 🔗 Live demo: [blinkstay.netlify.app](https://blinkstay.netlify.app/)

[![CI](https://github.com/qutubuddinkhan07/blinkstay-modular-monolith/actions/workflows/ci.yml/badge.svg)](https://github.com/qutubuddinkhan07/blinkstay-modular-monolith/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java%2025-Spring%20Boot%204-6DB33F?logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-Vite-61DAFB?logo=react&logoColor=black)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-Aiven-4169E1?logo=postgresql&logoColor=white)
![Deployed](https://img.shields.io/badge/deployed-Render%20%2B%20Netlify-success)

</div>

## Demo

https://github.com/user-attachments/assets/6e0ace0b-c67c-47ad-9766-521ee323b3ad

> Can't see the player? [Download the demo video](docs/screenshots/demo.mp4)

![BlinkStay home page](docs/screenshots/home.png)

---

## Table of contents

- [Demo](#demo)
- [Overview](#overview)
- [Features](#features)
- [Screenshots](#screenshots)
- [Tech stack](#tech-stack)
- [Architecture](#architecture)
- [Deployment and CI/CD](#deployment-and-cicd)
- [Testing](#testing)
- [Project structure](#project-structure)
- [Getting started](#getting-started)
- [API overview](#api-overview)
- [Design documents](#design-documents)
- [Roadmap](#roadmap)
- [Author](#author)

---

## Overview

BlinkStay is a booking platform with three roles:

| Role                     | What they can do                                                                                                                          |
| ------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------- |
| **USER** (guest)         | Browse and search listings on a map, save favorites, book rooms, pay, cancel, review stays and get notifications                          |
| **HOTEL_MANAGER** (host) | Apply to become a host, create and manage listings and rooms, publish or pause listings, view reservations and earnings, reply to reviews |
| **ADMIN**                | Review host requests, block or unblock users, suspend listings, remove reviews, and view all bookings and payments                        |

The backend is a **modular monolith**: each business area (auth, listing, room, booking, payment, earnings, review, notification) lives in its own package. Modules talk to each other through **domain events** and small shared interfaces instead of calling each other's internals, so the system can later be split into microservices.

---

## Features

### Authentication and accounts

- Sign-up with **email OTP verification**
- **JWT stored in HttpOnly cookies** with **CSRF protection** (`X-XSRF-TOKEN` header)
- **Short-lived access tokens (15 minutes) with rotating refresh tokens**: each refresh issues a new token, only a SHA-256 hash is stored, and reusing an old token signs the user out of every device (reuse detection)
- **"Keep me logged in"**: unticked, the session lasts 12 hours of inactivity; ticked, 30 days
- **Log out of all devices**; changing the password or deleting the account also ends every session
- Logout with **instant token revocation** (blocked-token table plus a scheduled cleanup job)
- The frontend refreshes the session silently on a 401 and retries the request once
- **Forgot password** flow with OTP and resend cooldown (HTTP 429 on rate limit)
- Profile: edit details, upload or remove profile photo (Cloudinary), change password
- **Delete account** with a 30-day window before the data is purged; an admin can restore the account within that window
- Role-based access with Spring method security

### Hosts

- **Become a host** request flow: user applies, admin approves or rejects
- Separate **host business profile** (`HotelManagerProfile`)
- Create listings with **image upload** (Cloudinary) and a **location picker** (Mapbox geocoding)
- Listing lifecycle: `DRAFT → PUBLISHED ⇄ PAUSED`, plus `SUSPENDED` by admin or when the owner is blocked
- Manage rooms for each listing
- **Reservations** view and host-side booking cancellation
- **Host calendar** showing each room's bookings day by day
- **Reviews page** to read and reply to guest reviews
- **Earnings dashboard** with an event-driven earnings ledger

### Booking and payments

- **Instant booking**, no host approval needed
- Availability is **computed per night** from existing bookings (no counters to drift out of sync)
- **15-minute payment hold**: unpaid bookings expire automatically
- **48-hour free cancellation** policy with refund handling
- Maximum stay of 30 nights
- **Razorpay (test mode)** checkout with signature verification and webhooks; the **webhook is the source of truth** for payment status
- A **mock payment gateway** for development, off in production unless explicitly enabled for demos
- Scheduled timers for booking completion, payment expiry and refunds
- Safe under concurrency (for example, a cancel racing a payment, or two cancels at once)

### Reviews and ratings

- Only a guest with a **completed stay** can review, **one review per booking**, so nobody can review a place they never stayed in
- **1 to 5 stars** with an optional comment (up to 1,000 characters)
- Guests can **edit or delete** their review; edited reviews are marked as edited
- Hosts can **reply** to a review (one reply per review); the guest gets an in-app notification
- Admins can remove abusive or fake reviews
- Each listing stores its **average rating and review count**, recalculated under a row lock so two reviews at the same time can't produce a wrong average
- Public, paged review list on the listing page (newest first)

### Discovery

- Explore page with categories, pagination and skeleton loading
- Listing detail page with gallery, map, rooms, reviews and date-range picker
- **Favorites**
- Help center, contact, legal and careers pages

### Administration

- Users table with search and filters, plus block or unblock with a reason
- Blocking a host **suspends all their listings**; unblocking **restores** the ones that were live
- Listing moderation: suspend or unsuspend with a reason
- Host request queue with a pending-count badge
- Admin overview, all bookings, and payments needing attention
- Cache admin endpoint

### Notifications

- **Email notifications** (OTP, booking and account events), sent asynchronously
- **In-app notification bell** with read and delete actions (bookings, payments, refunds, reviews and replies)

---

## Screenshots

### Explore and listings

| Explore                                       | Favorites                                                    |
| --------------------------------------------- | ------------------------------------------------------------ |
| ![Explore page](docs/screenshots/explore.png) | ![Favorites](docs/screenshots/listing/listing-favorites.png) |

| Listing details                                                  | Rooms and booking card                                              | Location map                                                        |
| ---------------------------------------------------------------- | ------------------------------------------------------------------- | ------------------------------------------------------------------- |
| ![Listing details](docs/screenshots/listing/listing-details.png) | ![Listing details 2](docs/screenshots/listing/listing-details2.png) | ![Listing details 3](docs/screenshots/listing/listing-details3.png) |

### Booking and payment

| Booking and payment                                              | My bookings                                              |
| ---------------------------------------------------------------- | -------------------------------------------------------- |
| ![Booking and payment](docs/screenshots/booking/booking-pay.png) | ![My bookings](docs/screenshots/booking/my-bookings.png) |

### Host

| Earnings dashboard                                             | Earnings by listing                                           |
| -------------------------------------------------------------- | ------------------------------------------------------------- |
| ![Earnings dashboard](docs/screenshots/host/earnings-page.png) | ![Earnings details](docs/screenshots/host/earnings-page2.png) |

| My listings                                           | Reservations                                            |
| ----------------------------------------------------- | ------------------------------------------------------- |
| ![My listings](docs/screenshots/host/my-listings.png) | ![Reservations](docs/screenshots/host/reservations.png) |

### Admin

| Overview                                               | Users and blocking                                               | Payments needing attention                                                          |
| ------------------------------------------------------ | ---------------------------------------------------------------- | ----------------------------------------------------------------------------------- |
| ![Admin overview](docs/screenshots/admin/overview.png) | ![Users and blocking](docs/screenshots/admin/users-blocking.png) | ![Payments needing attention](docs/screenshots/admin/payment-needing-attention.png) |

### Profile

<img src="docs/screenshots/user/profile-page.png" alt="Profile page" width="700"/>

---

## Tech stack

**Backend**

- Java 25, Spring Boot 4, Spring Security, Spring Data JPA (Hibernate)
- PostgreSQL (migrated from MySQL)
- JWT (cookie-based) and CSRF protection
- Caffeine cache
- Spring application events and `@Async` listeners
- Cloudinary (images), Mapbox (geocoding), Razorpay (payments, test mode), Zoho Mail API (emails)
- Swagger / OpenAPI (disabled in production)
- Maven (wrapper included)

**Frontend**

- React with Vite
- React Router
- Axios with global error-handling interceptors
- Redux Toolkit / RTK Query (notifications and listings)
- Tailwind CSS v4, Motion (animations)
- Sonner (toasts)

**Testing, CI/CD and hosting**

- JUnit 5, Mockito, AssertJ, Spring Boot test slices
- Testcontainers (real PostgreSQL in Docker for integration tests)
- JaCoCo (test coverage report)
- GitHub Actions
- Jira (Scrum sprints and backlog)
- Docker, Render (backend), Netlify (frontend), Aiven (managed PostgreSQL), UptimeRobot (uptime monitoring)

---

## Architecture

```
                ┌───────────────────────────────┐
                │     React frontend (Netlify)   │
                └──────────────┬────────────────┘
                               │  HTTPS, JWT cookie + CSRF header
                ┌──────────────▼────────────────┐
                │ Spring Boot modular monolith   │
                │          (Render)              │
                │  auth  listing  room  booking  │
                │  payment  earnings  review     │
                │  notification                  │
                │          ▲         │           │
                │          └─ events ┘           │
                └───┬────────┬────────┬──────────┘
                    │        │        │
            PostgreSQL   Cloudinary  Mapbox / Razorpay / Zoho Mail
             (Aiven)
```

- **`common`** holds what modules share: domain events (`UserBlockedEvent`, `ListingSuspendEvent`, `BookingConfirmedEvent`, ...), small contracts (`HostDirectory`, `UserDirectory`, `BookingGuard`, `BookingPayments`, `PaymentRefunds`, `ReviewableBookings`, `ListingRatings`), the global exception handler and a hotel clock.
- Modules **publish events** instead of calling each other. For example, blocking a user publishes `UserBlockedEvent`; the listing module listens and suspends that host's listings, and the notification module sends an email.
- Cache evictions run **after the transaction commits** (`AfterCommitCacheEvictor`) so the cache never holds data that was rolled back.

![Modules](docs/diagrams/02-modules.png)

![Event bus](docs/diagrams/02b-event-bus.png)

All diagrams are in [`docs/diagrams`](docs/diagrams) (PlantUML source `.puml` plus rendered `.png`):

| Area | Diagram |
| ---- | ------- |
| System | [Use cases](docs/diagrams/01-use-cases.png) · [Modules](docs/diagrams/02-modules.png) · [Event bus](docs/diagrams/02b-event-bus.png) · [Deployment](docs/diagrams/07-deployment.png) · [Data model](docs/diagrams/22-data-model.png) · [Target microservices split](docs/diagrams/06-microservices-target.png) |
| Accounts and security | [Sign-up with OTP](docs/diagrams/09-signup-with-otp.png) · [Login, session and logout](docs/diagrams/10-login-session-logout.png) · [Forgot password](docs/diagrams/11-forgot-password.png) · [Request security](docs/diagrams/12-request-security.png) · [User lifecycle](docs/diagrams/08-user-lifecycle.png) |
| Moderation | [Blocking a host](docs/diagrams/03-block-host-sequence.png) · [Blocked user's next request](docs/diagrams/04-blocked-user-next-request.png) · [Listing statuses](docs/diagrams/05-listing-statuses.png) |
| Bookings | [Booking statuses](docs/diagrams/13-booking-statuses.png) · [Create booking](docs/diagrams/14-create-booking-sequence.png) · [Cancel and refund](docs/diagrams/18-cancel-refund-sequence.png) |
| Payments | [Payment statuses](docs/diagrams/15-payment-statuses.png) · [Payment sequence](docs/diagrams/16-payment-sequence.png) · [Confirm-payment decision](docs/diagrams/17-confirm-payment-decision.png) · [Refund worker](docs/diagrams/19-refund-worker.png) |
| Other modules | [Notification pipeline](docs/diagrams/20-notification-pipeline.png) · [Review sequence](docs/diagrams/21-review-sequence.png) · [Earnings ledger](docs/diagrams/23-earnings-ledger.png) · [Frontend](docs/diagrams/24-frontend.png) |

---

## Deployment and CI/CD

| Part     | Hosted on                                       |
| -------- | ----------------------------------------------- |
| Frontend | **Netlify**                                     |
| Backend  | **Render** (Docker image built from `backend/`) |
| Database | **Aiven** managed PostgreSQL                    |
| Uptime   | **UptimeRobot** pings the API every 5 minutes   |

Every change goes through a branch and a pull request. Direct pushes to `main` are blocked:

```
 feature branch ──► Pull request ──► GitHub Actions CI
                        │              ├─ Detect changes (which folders changed?)
                        │              ├─ Backend tests  (./mvnw verify: unit + integration tests,
                        │              │                  JaCoCo coverage)  ← only if backend/ changed
                        │              └─ Frontend build (npm ci, lint, npm run build)
                        │                                 ← only if frontend/ changed
                        │
                        ├─► Netlify deploy preview (for frontend changes)
                        │
                        └─► Merge allowed only when the required checks are green

 merge to main ──► CI runs again on main
                     │
                     ├─► Render deploys the backend ONLY after CI is green
                     │   (and only when files under backend/ changed)
                     └─► Netlify deploys the frontend
```

- The workflow lives in [`.github/workflows/ci.yml`](.github/workflows/ci.yml).
- A **GitHub ruleset on `main`** requires a pull request with green `Backend tests` and `Frontend build` checks before anything can merge.
- CI runs **only the jobs whose folder changed**, so a frontend-only change doesn't wait for the backend test suite. If change detection fails, both jobs run (fail safe).
- Render's auto-deploy is set to **"After CI checks pass"**, so a failing test means no deploy.
- Render's build filter only watches `backend/**`, so frontend or docs changes don't restart the backend.
- Netlify builds from `frontend/` and creates a preview site for each frontend pull request.
- Work is planned in **Jira** sprints, and branch names and commits carry the issue key (for example `feat/BLINK-15-refresh-tokens`).

---

## Testing

| Type              | Naming  | What it covers                                                                         | Runs with       |
| ----------------- | ------- | -------------------------------------------------------------------------------------- | --------------- |
| Unit tests        | `*Test` | Business rules in plain Java with Mockito, no Spring or database, runs in milliseconds | `./mvnw test`   |
| Integration tests | `*IT`   | The whole Spring app against a **real PostgreSQL** started by Testcontainers           | `./mvnw verify` |

The backend has **300+ automated tests**, covering:

- **Business rules:** booking, availability, cancellation, refunds, payments, reviews and earnings
- **Repository queries** on a real PostgreSQL
- **Security:** URL access rules for every role, JWT filter reason codes, CSRF, CORS and the refresh-token flow
- **End-to-end flows over HTTP:** sign-up to booking to payment to cancellation
- **Concurrency:** two guests booking the last room, duplicate payment webhooks, double cancels and refund races

Some bugs were found by writing the test first, for example a registration bug where the password was hashed twice.

- Integration tests use the same PostgreSQL major version as production, not an in-memory database, so SQL and locking behave the same as in production.
- A shared container and Spring's context caching keep the integration tests fast.
- Test data builders keep each test short and focused on what matters.
- CI runs the full `./mvnw verify` on every backend pull request and on `main`, and uploads a JaCoCo coverage report.
- New features are built **test-first** (red → green → refactor).

---

## Project structure

```
blinkstay/
├── .github/workflows/ci.yml  GitHub Actions pipeline
│
├── backend/                  Spring Boot application
│   ├── src/main/java/com/blinkstay/
│   │   ├── auth/             users, JWT, OTP, host requests, admin users
│   │   ├── listing/          listings, images, geocoding, favorites, moderation
│   │   ├── room/             rooms per listing
│   │   ├── booking/          availability, bookings, cancellation, timers
│   │   ├── payment/          payment gateways (mock, Razorpay), webhooks, refunds
│   │   ├── earnings/         host earnings ledger and dashboard
│   │   ├── review/           reviews, ratings and host replies
│   │   ├── notification/     email and in-app notifications
│   │   ├── common/           shared events, contracts, exceptions, image storage
│   │   ├── seed/             sample data loader
│   │   └── BackendApplication.java
│   ├── src/main/resources/
│   │   ├── application.properties
│   │   ├── application-dev.properties
│   │   ├── application-prod.properties
│   │   └── seed/             sample listings and reviews (JSON)
│   ├── src/test/java/com/blinkstay/   unit (*Test) and integration (*IT) tests
│   ├── db/                   database schema scripts
│   ├── Dockerfile
│   └── pom.xml
│
├── frontend/                 React + Vite application
│   └── src/
│       ├── api/              axios instance, interceptors, error helpers
│       ├── components/       shared UI and layouts
│       ├── context/          auth, favorites, theme
│       ├── features/         about, admin, auth, bookings, favorites, home,
│       │                     host, listings, notifications, reviews, support, user
│       ├── routes/           app routes, guest and protected (role-based) routes
│       ├── store/            Redux store and RTK Query API
│       └── utils/            formatting, notifications, roles, hooks
│
└── docs/
    ├── 01-overview.md … 10-testing-the-api.md   project documentation
    ├── architecture/         deep dives: booking, payments, cancellation,
    │                         notifications, user lifecycle
    ├── diagrams/             PlantUML sources and rendered PNGs
    ├── frontend/             frontend architecture
    ├── plans/                planned features
    └── screenshots/          README images and demo video
```

Each backend module follows the same layout: `controller`, `dto`, `entities`, `enums`, `repository`, `service`, `serviceImpl`, and where needed `listener`, `timer` or `scheduler`.

---

## Getting started

### Prerequisites

- JDK 25
- Node.js 22 and npm
- PostgreSQL (local install or Docker)
- Docker Desktop (needed for the integration tests)
- Free accounts for Cloudinary, Mapbox and Razorpay (test mode) if you want those features

### 1. Start PostgreSQL

Use a local PostgreSQL install, or run it in Docker:

```bash
docker run -d --name blinkstay-postgres \
  -e POSTGRES_PASSWORD=your_password \
  -e POSTGRES_DB=blinkstay \
  -p 5432:5432 postgres:18
```

### 2. Configure the backend

Create `backend/.env` (it is not committed) and fill in the values that `application-dev.properties` reads, such as:

- database URL, username and password
- JWT secret
- Cloudinary cloud name, API key and secret
- Mapbox access token
- Razorpay key ID, key secret and webhook secret
- mail settings (with mail disabled, emails are printed to the console)

### 3. Run the backend

```bash
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

On Windows use `mvnw.cmd`. Sample listings (and, if enabled, sample reviews) are seeded on first start.

### 4. Run the frontend

Create `frontend/.env`:

```env
VITE_API_BASE_URL=http://localhost:9090
```

Then:

```bash
cd frontend
npm install
npm run dev
```

Open http://localhost:5173.

### 5. Run the tests

```bash
cd backend
./mvnw test      # unit tests only (no Docker needed)
./mvnw verify    # unit + integration tests (Docker Desktop must be running)

cd ../frontend
npm run lint
npm run build
```

> **Testing the API with Postman:** every non-GET request needs the `X-XSRF-TOKEN` header, copied from the `XSRF-TOKEN` cookie.

---

## API overview

The API is versioned by area. Full request and response details are in Swagger (local only) and in [`docs/05-api-reference.md`](docs/05-api-reference.md).

| Area                                                       | Base path                              |
| ---------------------------------------------------------- | -------------------------------------- |
| Auth (register, OTP, login, refresh, logout, logout from all devices, forgot/reset password) | `/api/v1/auth` |
| Admin users (list, block, unblock)                         | `/api/v2/admin/users`                  |
| Listings, publish/pause/resume, my listings                | `/api/v3/listings`                     |
| Admin listing moderation                                   | `/api/v3/admin/listings`               |
| Favorites                                                  | `/api/v3/favorites`                    |
| Availability and bookings                                  | `/api/v5/bookings`                     |
| Host reservations                                          | `/api/v5/host/bookings`                |
| Admin bookings                                             | `/api/v5/admin/bookings`               |
| Public reviews of a listing                                | `/api/v5/listings/{listingId}/reviews` |
| Write, edit, delete and reply to reviews                   | `/api/v5/reviews`                      |
| Admin review removal                                       | `/api/v5/admin/reviews`                |

---

## Design documents

The [`docs`](docs) folder holds the design behind the project (start with the [docs index](docs/README.md)):

| # | Document |
| - | -------- |
| 1 | [Overview](docs/01-overview.md) |
| 2 | [Requirements](docs/02-requirements.md) |
| 3 | [Architecture](docs/03-architecture.md) |
| 4 | [Data model](docs/04-data-model.md) |
| 5 | [API reference](docs/05-api-reference.md) |
| 6 | [Security](docs/06-security.md) |
| 7 | [Bookings and payments](docs/07-bookings-and-payments.md) |
| 8 | [Caching](docs/08-caching.md) |
| 9 | [Scaling and microservices](docs/09-scaling-and-microservices.md) |
| 10 | [Testing the API](docs/10-testing-the-api.md) |

**Architecture deep dives** in [`docs/architecture`](docs/architecture):
[Booking and payment](docs/architecture/b1-b2-booking-and-payment.md) ·
[Cancellation](docs/architecture/b3-cancellation.md) ·
[Razorpay payments](docs/architecture/b5-payments-razorpay.md) ·
[Notification module](docs/architecture/notification-module.md) ·
[User lifecycle events](docs/architecture/user-lifecycle-events.md)

**Frontend:** [Frontend architecture](docs/frontend/FRONTEND_ARCHITECTURE.md) · **Plans:** [Nearby listings](docs/plans/nearby-listings.md)

---

## Roadmap

- [x] Authentication, OTP sign-up, forgot password, profile
- [x] Host request flow and host business profile
- [x] Listings, rooms, statuses and admin moderation
- [x] Block/unblock users with event-driven listing suspension
- [x] Email and in-app notifications
- [x] Favorites
- [x] Booking with payment hold, cancellation and refunds
- [x] Razorpay test-mode payments with webhooks
- [x] Host earnings dashboard
- [x] Reviews and ratings
- [x] Migration from MySQL to PostgreSQL
- [x] Live deployment (Netlify, Render, Aiven)
- [x] Automated tests and CI/CD with GitHub Actions
- [x] Protected `main` branch, CI by changed folder, coverage report
- [x] Short-lived access tokens with rotating refresh tokens and reuse detection
- [x] "Keep me logged in" and log out of all devices
- [ ] Frontend tests (Vitest and React Testing Library)
- [ ] Monitoring with Prometheus and Grafana
- [ ] Split into microservices

---

## Author

**Qutubuddin Khan** · Java Full-Stack Developer · Bengaluru, India

Feedback and suggestions are welcome. Feel free to open an issue.
