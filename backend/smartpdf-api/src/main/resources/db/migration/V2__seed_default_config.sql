INSERT INTO app_config (
    package_name,
    min_supported_version_code,
    latest_version_code,
    subscription_product_id,
    subscription_base_plan_id,
    ads_enabled,
    interstitial_cooldown_seconds,
    privacy_policy_url,
    support_url,
    support_email
)
SELECT
    'com.satiiish.smartpdf',
    1,
    1,
    'pdfhelperr_premium_monthly',
    'monthly-auto-renewing',
    TRUE,
    180,
    'https://satiiish.github.io/pdfhelperr/privacy-policy.html',
    'https://satiiish.github.io/pdfhelperr/support.html',
    'gitsatish@gmail.com'
WHERE NOT EXISTS (
    SELECT 1 FROM app_config WHERE package_name = 'com.satiiish.smartpdf'
);
