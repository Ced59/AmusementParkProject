# syntax=docker/dockerfile:1

FROM mcr.microsoft.com/dotnet/sdk:10.0 AS build
WORKDIR /src

COPY AmusementPark.sln ./
COPY API/Directory.Build.props API/Directory.Build.targets ./API/
COPY API/AmusementPark.Core/AmusementPark.Core.csproj ./API/AmusementPark.Core/
COPY API/AmusementPark.Application/AmusementPark.Application.csproj ./API/AmusementPark.Application/
COPY API/AmusementPark.Infrastructure/AmusementPark.Infrastructure.csproj ./API/AmusementPark.Infrastructure/
COPY API/AmusementPark.WebAPI/AmusementPark.WebAPI.csproj ./API/AmusementPark.WebAPI/

RUN dotnet restore ./API/AmusementPark.WebAPI/AmusementPark.WebAPI.csproj

COPY API ./API
COPY MOBILE/tools/PackContracts/*.cs ./MOBILE/tools/PackContracts/
COPY MOBILE/contracts/packs/manifest-v1.schema.json MOBILE/contracts/packs/catalog-record-v1.schema.json MOBILE/contracts/packs/zones-records-v1.schema.json MOBILE/contracts/packs/items-records-v1.schema.json MOBILE/contracts/packs/points-records-v1.schema.json ./MOBILE/contracts/packs/
ARG BUILD_CONFIGURATION=Release
RUN --mount=type=secret,id=sixlabors_license_key,required=false \
    if [ -f /run/secrets/sixlabors_license_key ]; then \
        export SIXLABORS_LICENSE_KEY="$(cat /run/secrets/sixlabors_license_key)"; \
    fi && \
    dotnet publish ./API/AmusementPark.WebAPI/AmusementPark.WebAPI.csproj \
    --configuration "${BUILD_CONFIGURATION}" \
    --no-restore \
    --output /app/publish \
    /p:UseAppHost=false

FROM mcr.microsoft.com/dotnet/aspnet:10.0 AS runtime
WORKDIR /app

ENV ASPNETCORE_URLS=http://+:8080 \
    ASPNETCORE_ENVIRONMENT=Production \
    DOTNET_RUNNING_IN_CONTAINER=true

RUN apt-get update \
    && apt-get install -y --no-install-recommends \
        ca-certificates \
        curl \
        fontconfig \
        fonts-dejavu-core \
        fonts-noto-core \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system amusementpark \
    && useradd --system --gid amusementpark --home-dir /app --no-create-home amusementpark
COPY --from=build --chown=amusementpark:amusementpark /app/publish ./

USER amusementpark
EXPOSE 8080
ENTRYPOINT ["dotnet", "AmusementPark.WebAPI.dll"]
