# AIRA backend (Cloudflare Worker, set up from a phone browser)

1. Make a free account at dash.cloudflare.com.
2. Workers & Pages > Create > Create Worker > name it `aira` > Deploy.
3. Open the worker > Edit code > delete everything > paste all of `worker.js` > Deploy.
4. Worker > Settings > Variables and Secrets > Add (type **Secret**):
   - `ANTHROPIC_API_KEY` = your key from console.anthropic.com (API usage is billed by Anthropic)
   - `APP_TOKEN` = any long random string (e.g. 40 random letters and digits)
5. Copy the worker address (looks like `https://aira.YOURNAME.workers.dev`).
6. In AIRA > Settings enter that address and the same `APP_TOKEN`, then Save.

To rotate access, change `APP_TOKEN` in Cloudflare and in the app. The AI key is never in the APK.
