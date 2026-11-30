# Il jar si costruisce prima: `mvn -B package` (i test richiedono Docker). Volume per binari (data/images) e cache.
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY target/*.jar app.jar
VOLUME /app/data
# Porta HTTP: SERVER_PORT (7070 di default, come core.yml). EXPOSE la legge dalla stessa variabile.
ENV SERVER_PORT=7070
# Fuso orario della JVM: il giorno di ogni pasto (rs_intake.local_date) si calcola qui e si salva. L'immagine sarebbe in UTC e i pasti fra mezzanotte e
# l'1-2 finirebbero nel giorno prima, senza rimedio. Si cambia con `docker run -e TZ=...`.
ENV TZ=Europe/Rome
EXPOSE $SERVER_PORT
ENTRYPOINT ["java", "-jar", "app.jar"]
