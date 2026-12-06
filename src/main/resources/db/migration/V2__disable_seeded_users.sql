UPDATE users
SET active = FALSE,
    password_hash = '!',
    email = 'disabled-seed-' || id || '@invalid.local'
WHERE password_hash IN (
    '$2a$12$l8W4NpNj5IUkfYZCqerE7.0cdLTuDu90Mu9ksWApGSn7mOKcX.MG6',
    '$2a$12$2fMFgVQTulTvY2I40vyeK.cEr5dvXMBZtg1usCVr3s9WDk3iOqWxG'
);
