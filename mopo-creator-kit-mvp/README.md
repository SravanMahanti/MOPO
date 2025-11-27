# MOPO - Movie Promotions Platform

A complete web application for movie promotions with separate B2B (Studios) and B2C (Fans) portals.

## Features

### B2B Portal (Studios)
- Create and manage movie promotions
- Track engagement analytics
- Edit and delete promotions
- Dashboard with statistics
- **Video Supercuts**: Create short video clips from trailers for Instagram Reels
- **Instagram Integration**: Publish supercuts directly to Instagram as Reels

### B2C Portal (Fans)
- Browse all movie promotions
- View promotion details
- Participate in promotions
- Share promotions on social media

## Video Supercuts Feature

The Supercuts feature allows B2B users (Studios) to:
1. Create short video clips (3-90 seconds) from longer trailer videos
2. Preview and manage supercuts
3. Publish directly to Instagram as Reels

### Requirements for Supercuts
- **FFmpeg**: Must be installed on the server for video processing
- **Instagram API**: Required for publishing to Instagram (optional, for Instagram integration)

### Instagram Integration Setup

To enable Instagram publishing:

1. Create a Meta Developer account at https://developers.facebook.com
2. Create a new app and add Instagram Platform API
3. Configure OAuth redirect URI: `http://your-domain/b2b/instagram/callback`
4. Set environment variables:
   ```bash
   INSTAGRAM_CLIENT_ID=your_client_id
   INSTAGRAM_CLIENT_SECRET=your_client_secret
   INSTAGRAM_REDIRECT_URI=http://your-domain/b2b/instagram/callback
   ```
5. Request the following permissions:
   - `instagram_business_basic`
   - `instagram_business_content_publish`

**Note**: Instagram publishing requires a Business or Creator Instagram account connected to the Meta app.

## Demo Credentials

### Studio Account (B2B)
- Email: `studio@mopo.com`
- Password: `studio123`

### Fan Account (B2C)
- Email: `fan@mopo.com`
- Password: `fan123`

## Quick Start

### Using Maven
```bash
cd mopo-creator-kit-mvp
mvn spring-boot:run
```
Access the application at: http://localhost:8081

### Using Docker
```bash
cd mopo-creator-kit-mvp
docker build -t mopo-app .
docker run -p 8081:8081 mopo-app
```

## Technology Stack

- **Backend**: Spring Boot 3.2
- **Frontend**: Thymeleaf, Bootstrap 4, Font Awesome
- **Database**: H2 (in-memory for MVP, configurable for production)
- **Security**: Spring Security with role-based access control
- **Build**: Maven
- **Containerization**: Docker

## Deployment

### Environment Variables (Optional)
- `SERVER_PORT`: Change the default port (default: 8081)
- `SPRING_DATASOURCE_URL`: Database connection URL
- `SPRING_DATASOURCE_USERNAME`: Database username
- `SPRING_DATASOURCE_PASSWORD`: Database password
- `INSTAGRAM_CLIENT_ID`: Instagram API Client ID (for Instagram integration)
- `INSTAGRAM_CLIENT_SECRET`: Instagram API Client Secret (for Instagram integration)
- `INSTAGRAM_REDIRECT_URI`: OAuth callback URL (default: http://localhost:8081/b2b/instagram/callback)

### Production Deployment
For production deployment, update `application.properties`:
```properties
# Use PostgreSQL or MySQL for production
spring.datasource.url=jdbc:postgresql://your-db-host:5432/mopo
spring.datasource.username=your-username
spring.datasource.password=your-password
spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect
```

## Project Structure

```
mopo-creator-kit-mvp/
├── src/main/java/com/mopo/
│   ├── config/          # Security & Web configuration
│   ├── controller/      # B2B & B2C controllers
│   ├── entity/          # JPA entities
│   ├── repository/      # Data repositories
│   └── service/         # Business services
├── src/main/resources/
│   ├── templates/       # Thymeleaf templates
│   │   ├── b2b/        # B2B dashboard pages
│   │   ├── b2c/        # B2C dashboard pages
│   │   ├── login.html
│   │   ├── register.html
│   │   └── index.html  # Landing page
│   └── static/
│       ├── css/        # Stylesheets
│       └── img/        # Images
├── Dockerfile
└── pom.xml
```

## License
MIT License
