# 🌿 FoodSync – Food Waste Management System

### Good Food Deserves a Second Chance

FoodSync is a web-based food waste management platform designed to reduce food wastage by connecting food donors with NGOs and authorized receivers. It enables donors to share surplus food, allows NGOs to request available donations, and helps administrators manage the platform through a centralized system.

The platform aims to ensure that surplus food reaches people who need it instead of being wasted.


## 🎯 Project Objectives

- Reduce food wastage through digital food donation management.
- Connect restaurants, hostels, event organizers, and other food donors with NGOs.
- Make surplus food available to verified NGOs and authorized receivers.
- Improve food distribution through quantity-based allocation.
- Promote transparency and accountability in food donation.
- Use image verification to improve the authenticity of uploaded food images.

## ✨ Key Features

### 👤 User Management
- Separate login and registration for Donors, NGOs, and Admin.
- Role-based access and authentication.
- NGO registration and verification.
- Secure access to dashboard features.

### 🍱 Food Donation Management
- Donors can upload surplus food details.
- Add food name, quantity, pickup location, preparation time, and expiry time.
- Upload food images.
- GPS-based pickup location support.
- Track donation status.
- Manage donation history.

### 🏢 NGO Management
- NGO registration and admin verification.
- View available food donations.
- Request food based on requirements.
- Track request status.
- Receive food availability notifications.

### 📦 Smart Food Allocation
- Multiple NGOs can request portions of the same donation.
- Quantity-based approval and allocation.
- Prevents allocation beyond the available quantity.
- Tracks remaining food quantity.
- Automatically updates donation status.

### 🔍 AI-Based Food Image Verification
- Food image verification before accepting donations.
- Local food classification using MobileCLIP.
- Image analysis and forensic checks.
- Risk assessment to identify potentially suspicious uploads.

### 🔔 Notification System
- In-app food availability notifications.
- Firebase Cloud Messaging integration.
- Push notifications for supported devices.
- Notification read/unread management.

### 🚚 Delivery Management
- Delivery agent management.
- Delivery tracking features.
- Delivery dashboard.
- Pickup and delivery coordination.

### 🛡️ Admin Dashboard
- Manage users and NGOs.
- Verify NGO registrations.
- Monitor food donations.
- Manage platform activities.
- Support food donation transparency.

### 📱 Progressive Web Application (PWA)
- Responsive web interface.
- Installable application support.
- Web app manifest.
- Service worker integration.
- Mobile-friendly experience.

---

## 🛠️ Technology Stack

| Category | Technologies |
|---|---|
| Frontend | HTML, CSS, JavaScript |
| Backend | Java, Spring Boot |
| Database | MySQL |
| Authentication | Role-Based Authentication, Token-Based Authentication |
| AI / Image Verification | MobileCLIP, ONNX Runtime |
| Notifications | Firebase Cloud Messaging |
| Build Tool | Maven |
| Development Tools | VS Code, IntelliJ IDEA |
| Version Control | Git, GitHub |

---

## 🏗️ System Architecture

FoodSync follows a client-server architecture.

1. **Frontend:** Provides dashboards and interfaces for donors, NGOs, delivery agents, and administrators.
2. **Backend:** Spring Boot REST APIs handle authentication, donations, requests, allocation, and notifications.
3. **Database:** MySQL stores user information, donations, requests, and related records.
4. **AI Verification:** Analyzes uploaded food images to improve upload authenticity.
5. **Notification Service:** Firebase Cloud Messaging supports push notifications.

---

## 👥 User Roles

| Role | Responsibilities |
|---|---|
| Donor | Upload and manage food donations |
| NGO / Receiver | View available food and request donations |
| Admin | Verify NGOs and manage platform activities |
| Delivery Agent | Support food pickup and delivery coordination |

---

## ⚙️ Installation and Setup

### Prerequisites

- Java JDK 17
- MySQL 8.0+
- Git
- Maven (Maven Wrapper is included)

### 1. Clone the Repository

```bash
git clone https://github.com/sanjanard11/Food_waste_management_system.git
```

### 2. Navigate to the Project

```bash
cd Food_waste_management_system
```

### 3. Configure MySQL

Create the database:

```sql
CREATE DATABASE foodwaste_db;
```

Configure your database username and password in your local `application.properties` file.

### 4. Configure Firebase

Set up your Firebase project and configure the required credentials locally.

Do not upload service account JSON files, private keys, passwords, or API secrets to GitHub.

### 5. Run the Application

On Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

On Linux / macOS:

```bash
./mvnw spring-boot:run
```

### 6. Open the Application

```text
http://localhost:8080
```

---

## 📂 Project Structure

```text
FoodWasteManagementSystem/
│
├── src/
│   ├── main/
│   │   ├── java/com/foodwaste/foodwaste/
│   │   │   ├── controller/
│   │   │   ├── entity/
│   │   │   ├── repository/
│   │   │   ├── service/
│   │   │   └── security/
│   │   │
│   │   └── resources/
│   │       ├── models/
│   │       ├── static/
│   │       └── application.properties
│   │
│   └── test/
│
├── pom.xml
├── mvnw
├── mvnw.cmd
└── README.md
```

---

## 🌍 Expected Impact

- Reduces avoidable food wastage.
- Improves coordination between donors and NGOs.
- Encourages responsible food donation practices.
- Helps distribute available surplus food efficiently.
- Promotes community participation and social responsibility.

---

## 🔮 Future Enhancements

- Advanced AI-based food quality and authenticity analysis.
- Improved delivery route optimization.
- Real-time delivery tracking.
- Enhanced food demand prediction.
- More intelligent food allocation based on location and expiry time.
- Expanded NGO and donor network.

---

## 👩‍💻 Developed By

**Sanjana R D**

Computer Science and Engineering Student

GitHub: [@sanjanard11](https://github.com/sanjanard11)

**Project:** FoodSync – Food Waste Management System



### 🌱 FoodSync – Rescue Food. Share Hope. Reduce Waste.

*Turning surplus food into an opportunity to make a difference.*
