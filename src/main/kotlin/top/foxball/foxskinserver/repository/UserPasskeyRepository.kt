package top.foxball.foxskinserver.repository

import jakarta.transaction.Transactional
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import top.foxball.foxskinserver.entity.jdbc.UserPasskey

interface UserPasskeyRepository : JpaRepository<UserPasskey, Long> {
    /** 按凭据 ID 全局定位；凭据 ID 带唯一约束，最多命中一条。 */
    fun findByCredentialId(credentialId: ByteArray): UserPasskey?

    fun findAllByUserIdOrderByIdAsc(userId: Long): List<UserPasskey>

    fun countByUserId(userId: Long): Long

    /** 只删除属于该用户的通行密钥，返回实际删除的行数。 */
    @Modifying
    @Transactional
    @Query("delete from UserPasskey p where p.id = :id and p.userId = :userId")
    fun deleteOwnedById(
        @Param("id") id: Long,
        @Param("userId") userId: Long,
    ): Int
}
