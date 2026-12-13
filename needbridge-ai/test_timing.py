from dotenv import load_dotenv
load_dotenv()
import os, httpx, time

key = os.getenv('GEMINI_API_KEY', '')
model = 'gemini-3.8-flash'

client = httpx.Client(
    base_url='https://generativelanguage.googleapis.com/v1beta',
    timeout=httpx.Timeout(60, connect=10.0),
    follow_redirects=True,
)

body = {
    'contents': [{'role': 'user', 'parts': [{'text': 'Reply with exactly one word: ok'}]}],
    'generationConfig': {'temperature': 0.0, 'maxOutputTokens': 64}
}

print('Sending request...')
t0 = time.monotonic()
r = client.post(f'/models/{model}:generateContent', json=body, params={'key': key}, timeout=httpx.Timeout(60))
elapsed = time.monotonic() - t0
print(f'Status: {r.status_code}, elapsed: {elapsed:.1f}s')
data = r.json()
try:
    text = data['candidates'][0]['content']['parts'][0]['text']
    print('Response:', repr(text))
except Exception:
    import json
    print('Raw:', json.dumps(data, indent=2)[:400])
client.close()
