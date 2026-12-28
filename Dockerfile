FROM mcr.microsoft.com/dotnet/sdk:10.0 AS build
WORKDIR /workspace
COPY GradingSystem.csproj .
RUN dotnet restore GradingSystem.csproj
COPY Program.cs .
COPY Backend ./Backend
COPY wwwroot ./wwwroot
RUN dotnet publish GradingSystem.csproj -c Release --no-restore -o /publish

FROM mcr.microsoft.com/dotnet/aspnet:10.0
WORKDIR /app
COPY --from=build /publish .
COPY --from=build /workspace/wwwroot ./wwwroot
EXPOSE 8080
ENTRYPOINT ["dotnet", "GradingSystem.dll"]
