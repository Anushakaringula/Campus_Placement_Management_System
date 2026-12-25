#!/usr/bin/env bash
# Asks for a password and prints its BCrypt hash, made by the same encoder the application uses.
# It does not connect to any database, and the password is not saved or shown.
set -euo pipefail

REPO="${MAVEN_REPO:-$HOME/.m2/repository}"
newest() { find "$REPO/$1" -name "$2" 2>/dev/null | sort -V | tail -1; }
CRYPTO="$(newest org/springframework/security/spring-security-crypto 'spring-security-crypto-*[0-9].jar')"
LOGGING="$(newest commons-logging/commons-logging 'commons-logging-*[0-9].jar')"
if [[ -z "$CRYPTO" || -z "$LOGGING" ]]; then
  echo "Libraries not found. Run 'bash ./mvnw compile' in backend/ first." >&2
  exit 1
fi

read -rsp 'Password (8 to 64 characters, hidden): ' PASSWORD; echo >&2
read -rsp 'Repeat password: ' REPEATED; echo >&2
if [[ "$PASSWORD" != "$REPEATED" ]]; then echo 'The passwords do not match.' >&2; exit 1; fi
if (( ${#PASSWORD} < 8 || ${#PASSWORD} > 64 )); then echo 'Use 8 to 64 characters.' >&2; exit 1; fi
if (( $(printf '%s' "$PASSWORD" | wc -c) > 72 )); then echo 'Use at most 72 bytes.' >&2; exit 1; fi

DIR="$(mktemp -d)"
trap 'rm -rf "$DIR"' EXIT
cat > "$DIR/HashPassword.java" <<'JAVA'
import java.nio.charset.StandardCharsets;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class HashPassword {
    public static void main(String[] args) throws Exception {
        String password = new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
        System.out.println(new BCryptPasswordEncoder().encode(password));
    }
}
JAVA
# Sent through a pipe, because command arguments are visible to other users in the process list.
printf '%s' "$PASSWORD" | java -cp "$CRYPTO:$LOGGING" "$DIR/HashPassword.java"
