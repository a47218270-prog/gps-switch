package com.gpsswitch.locationchanger.domain.model

/** Every problem the app can explain to the user. Each has its own message and fix button. */
enum class AppError {
    PermissionDenied,
    GpsDisabled,
    MockNotConfigured,
    MapUnavailable,
    NetworkFailure,
    InvalidCoordinates,
    ServiceStopped,
    NoResults
}
