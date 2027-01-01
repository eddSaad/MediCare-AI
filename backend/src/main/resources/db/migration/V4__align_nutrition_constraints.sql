-- A database created by Hibernate has other constraint names than V2 and V3, and misses three checks.
-- After this file, old and new databases have the same constraints.

ALTER TABLE nutrition_profiles
    DROP CONSTRAINT IF EXISTS fk1dydq5mj4loaovuejgugaqcdx,
    DROP CONSTRAINT IF EXISTS fk_nutrition_profiles_user_id,
    ADD CONSTRAINT fk_nutrition_profiles_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE;

ALTER TABLE diet_plans
    DROP CONSTRAINT IF EXISTS fkhcmajls5yy0lxi25yg3r8jjwl,
    DROP CONSTRAINT IF EXISTS fk9ihwqwittskd35uv4vgl2uk6s,
    DROP CONSTRAINT IF EXISTS diet_plans_plan_type_check,
    DROP CONSTRAINT IF EXISTS diet_plans_status_check,
    DROP CONSTRAINT IF EXISTS fk_diet_plans_user_id,
    DROP CONSTRAINT IF EXISTS fk_diet_plans_assessment_id,
    DROP CONSTRAINT IF EXISTS ck_diet_plans_result_valid,
    DROP CONSTRAINT IF EXISTS ck_diet_plans_type,
    DROP CONSTRAINT IF EXISTS ck_diet_plans_profile_version,
    ADD CONSTRAINT fk_diet_plans_user_id FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    ADD CONSTRAINT fk_diet_plans_assessment_id FOREIGN KEY (assessment_id) REFERENCES risk_assessments (id) ON DELETE SET NULL,
    ADD CONSTRAINT ck_diet_plans_result_valid CHECK (status = 'VALID'),
    ADD CONSTRAINT ck_diet_plans_type CHECK (plan_type IN ('DAILY', 'WEEKLY')),
    ADD CONSTRAINT ck_diet_plans_profile_version CHECK (profile_version > 0);
