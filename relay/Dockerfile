# Built from the repository root (compose.yaml does that), for the shared build settings.
FROM mcr.microsoft.com/dotnet/sdk:10.0 AS build
WORKDIR /src
COPY Directory.Build.props .editorconfig ./
COPY relay/src/Edgepad.Relay/ relay/src/Edgepad.Relay/
RUN dotnet publish relay/src/Edgepad.Relay -c Release -o /app -p:RestoreLockedMode=true

FROM mcr.microsoft.com/dotnet/aspnet:10.0
WORKDIR /app
COPY --from=build /app .
USER $APP_UID
ENTRYPOINT ["dotnet", "Edgepad.Relay.dll"]
