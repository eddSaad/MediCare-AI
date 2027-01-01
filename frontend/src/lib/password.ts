export const PASSWORD_HINT = "8 caractères minimum, dont un chiffre.";

// Limit of BCrypt in the backend, in bytes: an accented letter takes two
const MAX_BYTES = 72;

/** What is wrong with a new password, or undefined. */
export function passwordProblem(password: string): string | undefined {
  if (password.length < 8 || !/\d/.test(password)) return PASSWORD_HINT;
  if (new TextEncoder().encode(password).length > MAX_BYTES) {
    return "Mot de passe trop long : 72 caractères maximum, une lettre accentuée compte double.";
  }
  return undefined;
}
