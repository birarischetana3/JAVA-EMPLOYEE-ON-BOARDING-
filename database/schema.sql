-- =====================================================================
-- Enterprise Employee Onboarding & Workforce Management System
-- MySQL 8 schema. Generated from the JPA entities by Hibernate
-- (MySQLDialect), so it matches the code exactly.
-- Regenerate: see README "Database schema".
--
-- Tables: departments, employees, users, documents, onboarding_tasks,
--         managers, employee_history
-- Usage:  mysql -u root -p < database/schema.sql
-- =====================================================================
CREATE DATABASE IF NOT EXISTS onboarding_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE onboarding_db;

    create table departments (
        active bit not null,
        created_at datetime(6) not null,
        id bigint not null auto_increment,
        updated_at datetime(6) not null,
        name varchar(100) not null,
        description varchar(500),
        primary key (id)
    ) engine=InnoDB;

    create table documents (
        created_at datetime(6) not null,
        employee_id bigint not null,
        id bigint not null auto_increment,
        size_bytes bigint not null,
        updated_at datetime(6) not null,
        uploaded_at datetime(6) not null,
        verified_at datetime(6),
        content_type varchar(50) not null,
        stored_filename varchar(80) not null,
        uploaded_by varchar(150) not null,
        verified_by varchar(150),
        remarks varchar(1000),
        original_filename varchar(255) not null,
        document_type enum ('ADDRESS_PROOF','EDUCATIONAL_CERTIFICATE','IDENTITY_PROOF','PHOTOGRAPH','PREVIOUS_EMPLOYMENT','RESUME') not null,
        verification_status enum ('PENDING','REJECTED','VERIFIED') not null,
        primary key (id)
    ) engine=InnoDB;

    create table employee_history (
        created_at datetime(6) not null,
        employee_id bigint not null,
        id bigint not null auto_increment,
        updated_at datetime(6) not null,
        action varchar(20) not null,
        field_name varchar(50),
        changed_by varchar(150) not null,
        new_value varchar(500),
        old_value varchar(500),
        primary key (id)
    ) engine=InnoDB;

    create table employees (
        date_of_birth date not null,
        date_of_joining date not null,
        created_at datetime(6) not null,
        department_id bigint,
        id bigint not null auto_increment,
        manager_verified_at datetime(6),
        onboarding_completed_at datetime(6),
        reporting_manager_id bigint,
        updated_at datetime(6) not null,
        contact_number varchar(20) not null,
        employee_code varchar(20),
        designation varchar(100) not null,
        full_name varchar(120) not null,
        email varchar(150) not null,
        manager_verified_by varchar(150),
        educational_qualification varchar(200) not null,
        address varchar(500) not null,
        manager_verification_note varchar(500),
        employment_type enum ('CONTRACT','FULL_TIME','INTERN','PART_TIME') not null,
        gender enum ('FEMALE','MALE','OTHER','PREFER_NOT_TO_SAY') not null,
        onboarding_status enum ('COMPLETED','IN_PROGRESS') not null,
        status enum ('ACTIVE','INACTIVE') not null,
        primary key (id)
    ) engine=InnoDB;

    create table managers (
        created_at datetime(6) not null,
        department_id bigint not null,
        employee_id bigint not null,
        id bigint not null auto_increment,
        updated_at datetime(6) not null,
        title varchar(100),
        primary key (id)
    ) engine=InnoDB;

    create table onboarding_tasks (
        completed bit not null,
        completed_at datetime(6),
        created_at datetime(6) not null,
        employee_id bigint not null,
        id bigint not null auto_increment,
        updated_at datetime(6) not null,
        completed_by varchar(150),
        remarks_by varchar(150),
        remarks varchar(1000),
        stage enum ('DEPARTMENT_ALLOCATION','DOCUMENT_SUBMISSION','DOCUMENT_VERIFICATION','MANAGER_ASSIGNMENT','ONBOARDING_COMPLETED','REGISTRATION') not null,
        primary key (id)
    ) engine=InnoDB;

    create table users (
        enabled bit not null,
        must_change_password bit not null,
        created_at datetime(6) not null,
        employee_id bigint,
        id bigint not null auto_increment,
        updated_at datetime(6) not null,
        password_hash varchar(100) not null,
        email varchar(150) not null,
        role enum ('EMPLOYEE','HR','MANAGER') not null,
        primary key (id)
    ) engine=InnoDB;

    alter table departments 
       add constraint uk_departments_name unique (name);

    create index idx_documents_employee 
       on documents (employee_id, document_type);

    create index idx_documents_status 
       on documents (verification_status);

    alter table documents 
       add constraint uk_documents_stored_name unique (stored_filename);

    create index idx_history_employee 
       on employee_history (employee_id, created_at);

    create index idx_employees_full_name 
       on employees (full_name);

    create index idx_employees_department 
       on employees (department_id);

    create index idx_employees_joining 
       on employees (date_of_joining);

    create index idx_employees_status 
       on employees (status, onboarding_status);

    alter table employees 
       add constraint uk_employees_email unique (email);

    alter table employees 
       add constraint uk_employees_code unique (employee_code);

    alter table managers 
       add constraint uk_managers_employee unique (employee_id);

    alter table managers 
       add constraint uk_managers_department unique (department_id);

    alter table onboarding_tasks 
       add constraint uk_onboarding_employee_stage unique (employee_id, stage);

    alter table users 
       add constraint uk_users_email unique (email);

    alter table users 
       add constraint uk_users_employee unique (employee_id);

    alter table documents 
       add constraint fk_documents_employee 
       foreign key (employee_id) 
       references employees (id);

    alter table employee_history 
       add constraint fk_history_employee 
       foreign key (employee_id) 
       references employees (id);

    alter table employees 
       add constraint fk_employees_department 
       foreign key (department_id) 
       references departments (id);

    alter table employees 
       add constraint fk_employees_reporting_manager 
       foreign key (reporting_manager_id) 
       references managers (id);

    alter table managers 
       add constraint fk_managers_department 
       foreign key (department_id) 
       references departments (id);

    alter table managers 
       add constraint fk_managers_employee 
       foreign key (employee_id) 
       references employees (id);

    alter table onboarding_tasks 
       add constraint fk_onboarding_employee 
       foreign key (employee_id) 
       references employees (id);

    alter table users 
       add constraint fk_users_employee 
       foreign key (employee_id) 
       references employees (id);
