# New Generation AI

A starter full-stack AI assistant project with:
- React + Vite frontend
- Java 17 + Spring Boot backend
- MySQL chat history storage
- Gemini API integration (optional; configure your own API key)
- Browser speech input/output where supported
- CSV upload preview and basic local analysis

## Requirements
- Java 17+
- Maven 3.9+
- Node.js 20+
- MySQL 8+

## 1. Create the database
Run `database/schema.sql` in MySQL Workbench.

## 2. Configure the backend
Open `backend/src/main/resources/application.properties`.
Set your MySQL username/password using environment variables:
- `DB_USERNAME` (default: root)
- `DB_PASSWORD` (default: blank)
- `GEMINI_API_KEY` (your own Gemini API key)
- `GEMINI_MODEL` (default: gemini-2.0-flash)

Never commit real API keys or passwords to GitHub.

## 3. Start the backend
From the `backend` folder:
```bash
mvn spring-boot:run
```
Local Backend: http://127.0.0.1:8080

## 4. Start the frontend
From the `frontend` folder:
```bash
npm install
npm run dev -- --port 5174 --strictPort
```
Local Frontend: http://127.0.0.1:5174

## Notes
- If `GEMINI_API_KEY` is missing, the backend returns a clear setup message rather than pretending to generate an AI answer.
- CSV analysis runs in the browser for a lightweight demo; it does not upload your CSV to the server.
- Voice features depend on browser support and microphone permission.
- This is a development starter, not a production deployment. Add authentication, rate limiting, stronger validation, and secret management before public deployment.


