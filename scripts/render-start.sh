#!/bin/sh

# Probe the production TLS path before JDBC initializes. The probe sends no database credentials.
case "${SPRING_DATASOURCE_URL:-}" in
    jdbc:postgresql://*.pooler.supabase.com:5432/postgres\?*)
        endpoint=${SPRING_DATASOURCE_URL#jdbc:postgresql://}
        endpoint=${endpoint%%/*}
        host=${endpoint%:*}
        ca=/etc/secrets/supabase-ca.crt

        if ! printf '%s\n' "$host" | grep -Eq '^[A-Za-z0-9.-]+\.pooler\.supabase\.com$'; then
            printf 'VESPER_TLS: unexpected pooler hostname format\n'
        elif [ -r "$ca" ]; then
            probe=$(timeout 8 openssl s_client -starttls postgres -connect "$endpoint" \
                -servername "$host" -verify_hostname "$host" -CAfile "$ca" \
                -verify_return_error -brief </dev/null 2>&1)
            result=$?
            if printf '%s\n' "$probe" | grep -q 'Verification: OK'; then
                printf 'VESPER_TLS: native verification succeeded (%s)\n' \
                    "$(printf '%s\n' "$probe" | sed -n 's/^Protocol version: //p' | head -n 1)"
            elif [ "$result" -eq 124 ] || [ "$result" -eq 143 ]; then
                printf 'VESPER_TLS: native negotiation timed out\n'
            else
                printf 'VESPER_TLS: native negotiation failed (exit %s)\n' "$result"
                printf '%s\n' "$probe" | grep -Ei 'verify error|error:|refused|reset' | head -n 2
            fi
        else
            printf 'VESPER_TLS: CA file is not readable\n'
        fi
        ;;
esac

exec java -jar /app/app.jar "$@"
