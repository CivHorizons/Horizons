-- Until now everyone saw everyone, so every existing role keeps seeing its group's members
UPDATE group_role SET permissions = array_append(permissions, 'SEE_MEMBERS_ON_MAP'), updated_at = now()
WHERE NOT ('SEE_MEMBERS_ON_MAP' = ANY(permissions));
