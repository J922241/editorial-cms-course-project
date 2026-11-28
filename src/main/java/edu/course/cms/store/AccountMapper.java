package edu.course.cms.store;

import org.apache.ibatis.annotations.*;

@Mapper
public interface AccountMapper {
    record Credential(long staffId, String username, String secretHash) {}

    @Select("SELECT a.staff_id,a.username,a.secret_hash FROM cms_account a JOIN staff s ON s.id=a.staff_id WHERE username=#{name} AND s.enabled=TRUE")
    Credential credential(String name);

    @Select("SELECT NEXT VALUE FOR registered_staff_ids")
    long nextStaff();

    @Insert("INSERT INTO staff(id,name) VALUES(#{id},#{name})")
    void addStaff(long id, String name);

    @Insert("INSERT INTO cms_account(staff_id,username,secret_hash) VALUES(#{id},#{username},#{hash})")
    void addAccount(long id,String username,String hash);

    @Insert("INSERT INTO staff_role(staff_id,role_id) VALUES(#{id},2)")
    void assignEditor(long id);

    @Select("SELECT COUNT(*) FROM cms_account WHERE staff_id=#{staff}")
    int hasAccount(long staff);
}
