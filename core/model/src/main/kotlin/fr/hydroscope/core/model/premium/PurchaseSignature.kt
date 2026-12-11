package fr.hydroscope.core.model.premium

import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/**
 * Vérification locale de la signature d'un achat Google Play avec la clé publique de licence de
 * l'application (Play Console › Monétiser › Configuration de la monétisation). Cette clé est
 * publique : elle peut figurer dans l'application. Ce contrôle détecte une réponse falsifiée sur
 * le téléphone ; il ne remplace pas une vérification par un serveur (docs/BILLING.md).
 */
object PurchaseSignature {
    fun verify(publicKeyBase64: String, signedData: String, signatureBase64: String): Boolean = runCatching {
        val key = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(Base64.getMimeDecoder().decode(publicKeyBase64.trim())))
        Signature.getInstance("SHA1withRSA").run {
            initVerify(key)
            update(signedData.toByteArray(Charsets.UTF_8))
            verify(Base64.getMimeDecoder().decode(signatureBase64.trim()))
        }
    }.getOrDefault(false)
}
