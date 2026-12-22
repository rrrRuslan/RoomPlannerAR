package com.roomplannerar.feature.launch

import com.roomplannerar.core.data.launch.ClientPolicy
import com.roomplannerar.core.data.launch.LaunchSnapshot
import com.roomplannerar.core.data.launch.StoreLinks

/**
 * Opens the store page: the link from the configuration when it is an allowed form, then the default pages
 * (design.md, section 3). False when nothing could be opened.
 */
internal fun openStorePage(
    snapshot: LaunchSnapshot?,
    opener: StoreOpener,
): Boolean {
    val configured = snapshot?.clientConfig?.let { ClientPolicy.fromClientConfig(it) }?.storeUrl
    return StoreLinks.candidates(configured).any { opener.open(it) }
}
