package tech.zhenbei.unilibs.dsl.core.service.convert

import tech.zhenbei.unilibs.dsl.api.domain.enums.DslPageStatus
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageSummaryResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageVersionDetailResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslPageVersionResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslTemplateResp
import tech.zhenbei.unilibs.dsl.api.domain.resp.DslTemplateSummaryResp
import tech.zhenbei.unilibs.dsl.core.entity.DslPageEntity
import tech.zhenbei.unilibs.dsl.core.entity.DslPageTemplateEntity
import tech.zhenbei.unilibs.dsl.core.entity.DslPageVersionEntity

import java.util.Objects

/**
 * 实体 → 读模型映射。publishedVersion 由服务层解析指针后传入（实体只存 version id）；
 * draftDirty = 已发布且草稿 JSON 与发布快照不一致（借鉴原 diy「待更新」徽标）。
 */
object DslPageViews {

    @JvmStatic
    fun toResp(page: DslPageEntity, publishedVersion: Int?): DslPageResp {
        return DslPageResp(
                page.uuid!!,
                page.pageKey!!,
                page.name!!,
                page.catalogUuid,
                page.schemaVersion!!,
                if (page.status == null) null else page.status!!.name.lowercase(),
                publishedVersion,
                page.draftJson!!,
                page.publishedAt,
                page.createdAt,
                page.updatedAt)
    }

    @JvmStatic
    fun toSummary(page: DslPageEntity, publishedVersion: Int?, draftDirty: Boolean): DslPageSummaryResp {
        return DslPageSummaryResp(
                page.uuid!!,
                page.pageKey!!,
                page.name!!,
                page.catalogUuid,
                if (page.status == null) null else page.status!!.name.lowercase(),
                publishedVersion,
                draftDirty,
                page.updatedAt)
    }

    @JvmStatic
    fun toTemplateResp(template: DslPageTemplateEntity): DslTemplateResp {
        return DslTemplateResp(
                template.uuid!!,
                template.title!!,
                template.schemaVersion!!,
                template.schemaJson!!,
                template.createdAt,
                template.updatedAt)
    }

    @JvmStatic
    fun toTemplateSummary(template: DslPageTemplateEntity): DslTemplateSummaryResp {
        return DslTemplateSummaryResp(
                template.uuid!!,
                template.title!!,
                template.schemaVersion!!,
                template.createdAt,
                template.updatedAt)
    }

    @JvmStatic
    fun toVersionResp(version: DslPageVersionEntity): DslPageVersionResp {
        return DslPageVersionResp(
                version.uuid!!,
                version.version,
                version.schemaVersion!!,
                version.createdAt)
    }

    @JvmStatic
    fun toVersionDetail(version: DslPageVersionEntity): DslPageVersionDetailResp {
        return DslPageVersionDetailResp(
                version.version,
                version.schemaVersion!!,
                version.schemaJson!!,
                version.createdAt)
    }

    /**
     * 小写 code 反解（C 端/控制台统一小写对外）。
     */
    @JvmStatic
    fun isPublished(page: DslPageEntity): Boolean {
        return Objects.equals(page.status, DslPageStatus.PUBLISHED)
    }
}
